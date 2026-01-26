#!/bin/bash
# ============================================
# AI Customer Service - Linux/macOS Startup Script
# ============================================

set -e

SERVICE_NAME="ai-customer-service"
JAR_NAME="ai-customer-service.jar"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="${SCRIPT_DIR}/spring-boot-service"

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Default JVM options
JVM_OPTS="-Xms512m -Xmx1024m -XX:+UseG1GC -XX:MaxGCPauseMillis=200"
JVM_OPTS="${JVM_OPTS} -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=logs/heapdump.hprof"
JVM_OPTS="${JVM_OPTS} -Dfile.encoding=UTF-8"

# Spring profiles
SPRING_PROFILES="${1:-dev}"

# AWS configuration (set these environment variables before running)
AWS_REGION="${AWS_REGION:-us-east-1}"
SAGEMAKER_ENDPOINT_CONTROL="${SAGEMAKER_ENDPOINT_CONTROL:-ai-cs-model-control}"
SAGEMAKER_ENDPOINT_TREATMENT="${SAGEMAKER_ENDPOINT_TREATMENT:-ai-cs-model-treatment}"

# Logging
log_info() {
    echo -e "${BLUE}[INFO]${NC} $1"
}

log_success() {
    echo -e "${GREEN}[SUCCESS]${NC} $1"
}

log_warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

log_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

# Print header
print_header() {
    echo ""
    echo "=========================================="
    echo "   ${SERVICE_NAME}"
    echo "=========================================="
    echo ""
    log_info "Profile: ${SPRING_PROFILES}"
    log_info "AWS Region: ${AWS_REGION}"
    log_info "SageMaker Endpoint (Control): ${SAGEMAKER_ENDPOINT_CONTROL}"
    log_info "SageMaker Endpoint (Treatment): ${SAGEMAKER_ENDPOINT_TREATMENT}"
    echo ""
}

# Check Java version
check_java() {
    if ! command -v java &> /dev/null; then
        log_error "Java is not installed or not in PATH"
        log_error "Please install JDK 21 or later"
        exit 1
    fi

    JAVA_VERSION=$(java -version 2>&1 | head -n 1 | awk -F '"' '{print $2}' | cut -d'.' -f1)
    if [[ "${JAVA_VERSION}" -lt 21 ]]; then
        log_error "Java version ${JAVA_VERSION} is not supported"
        log_error "Please install JDK 21 or later"
        exit 1
    fi
    log_info "Java version: ${JAVA_VERSION}"
}

# Build project if JAR not found
build_project() {
    if [[ ! -f "${PROJECT_DIR}/target/${JAR_NAME}" ]]; then
        log_info "JAR not found, building project..."
        cd "${PROJECT_DIR}"
        
        if [[ -f "mvnw" ]]; then
            chmod +x mvnw
            ./mvnw clean package -DskipTests -q
        elif command -v mvn &> /dev/null; then
            mvn clean package -DskipTests -q
        else
            log_error "Maven not found. Please install Maven or use the Maven wrapper."
            exit 1
        fi
        
        log_success "Build completed"
    fi
}

# Find JAR file
find_jar() {
    JAR_PATH=""
    
    # First try to find SNAPSHOT jar
    for f in "${PROJECT_DIR}"/target/*.jar; do
        if [[ "$f" == *"SNAPSHOT"* ]]; then
            JAR_PATH="$f"
            break
        fi
    done
    
    # If not found, use any jar
    if [[ -z "${JAR_PATH}" ]]; then
        for f in "${PROJECT_DIR}"/target/*.jar; do
            if [[ -f "$f" ]]; then
                JAR_PATH="$f"
                break
            fi
        done
    fi
    
    if [[ -z "${JAR_PATH}" ]]; then
        log_error "No JAR file found in target directory"
        exit 1
    fi
    
    echo "${JAR_PATH}"
}

# Graceful shutdown handler
shutdown_handler() {
    log_warn "Received shutdown signal, stopping ${SERVICE_NAME}..."
    if [[ -n "${APP_PID}" ]]; then
        kill -TERM "${APP_PID}" 2>/dev/null || true
        wait "${APP_PID}" 2>/dev/null || true
    fi
    log_info "${SERVICE_NAME} stopped"
    exit 0
}

# Main function
main() {
    print_header
    check_java
    
    # Create logs directory
    mkdir -p "${PROJECT_DIR}/logs"
    
    # Change to project directory
    cd "${PROJECT_DIR}"
    
    # Build if necessary
    build_project
    
    # Find JAR
    JAR_PATH=$(find_jar)
    
    log_info "Starting ${SERVICE_NAME}..."
    log_info "JAR: ${JAR_PATH}"
    log_info "JVM Options: ${JVM_OPTS}"
    echo ""
    
    # Set up signal handlers
    trap shutdown_handler SIGTERM SIGINT
    
    # Start the application
    java ${JVM_OPTS} \
        -Dspring.profiles.active="${SPRING_PROFILES}" \
        -Daws.region="${AWS_REGION}" \
        -Dsagemaker.endpoint.control="${SAGEMAKER_ENDPOINT_CONTROL}" \
        -Dsagemaker.endpoint.treatment="${SAGEMAKER_ENDPOINT_TREATMENT}" \
        -jar "${JAR_PATH}" &
    
    APP_PID=$!
    
    log_success "${SERVICE_NAME} started with PID: ${APP_PID}"
    
    # Wait for the application to exit
    wait "${APP_PID}"
    EXIT_CODE=$?
    
    if [[ ${EXIT_CODE} -ne 0 ]]; then
        log_error "Application exited with error code ${EXIT_CODE}"
        exit ${EXIT_CODE}
    fi
}

# Run main function
main "$@"
