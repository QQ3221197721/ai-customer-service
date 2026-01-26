# ============================================
# AI Customer Service - Makefile
# MLOps快捷命令集合
# ============================================

.PHONY: help build test run docker-build docker-run deploy rollback clean

# 变量
APP_NAME = ai-customer-service
VERSION ?= 1.0.0
DOCKER_REPO ?= your-account.dkr.ecr.ap-northeast-1.amazonaws.com
IMAGE_TAG = $(DOCKER_REPO)/$(APP_NAME):$(VERSION)

# 默认目标
help:
	@echo "============================================"
	@echo "AI Customer Service - 可用命令"
	@echo "============================================"
	@echo ""
	@echo "开发:"
	@echo "  make build       - Maven构建项目"
	@echo "  make test        - 运行单元测试"
	@echo "  make run         - 本地启动服务"
	@echo "  make dev         - 启动本地开发环境 (docker-compose)"
	@echo ""
	@echo "Docker:"
	@echo "  make docker-build  - 构建Docker镜像"
	@echo "  make docker-push   - 推送镜像到ECR"
	@echo "  make docker-run    - 本地运行Docker容器"
	@echo ""
	@echo "部署:"
	@echo "  make deploy        - 部署到K8s"
	@echo "  make deploy-prod   - 部署到生产环境"
	@echo "  make rollback      - 回滚到上一版本"
	@echo ""
	@echo "MLOps:"
	@echo "  make trigger-pipeline  - 触发SageMaker训练流水线"
	@echo "  make check-pipeline    - 检查流水线状态"
	@echo "  make approve-model     - 审批模型上线"
	@echo "  make update-endpoint   - 更新SageMaker端点"
	@echo ""
	@echo "A/B测试:"
	@echo "  make ab-status     - 查看A/B测试状态"
	@echo "  make ab-traffic    - 调整流量分配"
	@echo ""
	@echo "监控:"
	@echo "  make metrics       - 查看关键指标"
	@echo "  make logs          - 查看服务日志"
	@echo ""

# ============================================
# 开发命令
# ============================================
build:
	@echo ">>> 构建项目..."
	cd spring-boot-service && mvn clean package -DskipTests
	@echo "✅ 构建完成"

test:
	@echo ">>> 运行测试..."
	cd spring-boot-service && mvn test
	@echo "✅ 测试完成"

test-coverage:
	@echo ">>> 运行测试并生成覆盖率报告..."
	cd spring-boot-service && mvn test jacoco:report
	@echo "✅ 覆盖率报告已生成: spring-boot-service/target/site/jacoco/index.html"

run:
	@echo ">>> 启动本地服务..."
	cd spring-boot-service && mvn spring-boot:run

dev:
	@echo ">>> 启动本地开发环境..."
	docker-compose up -d
	@echo "✅ 开发环境已启动"
	@echo "   API: http://localhost:8080/api/v1/health"
	@echo "   Prometheus: http://localhost:9090"
	@echo "   Grafana: http://localhost:3000 (admin/admin)"

dev-down:
	@echo ">>> 停止本地开发环境..."
	docker-compose down

# ============================================
# Docker命令
# ============================================
docker-build:
	@echo ">>> 构建Docker镜像: $(IMAGE_TAG)..."
	cd spring-boot-service && docker build -t $(IMAGE_TAG) .
	@echo "✅ 镜像构建完成"

docker-push: docker-build
	@echo ">>> 推送镜像到ECR..."
	aws ecr get-login-password --region ap-northeast-1 | docker login --username AWS --password-stdin $(DOCKER_REPO)
	docker push $(IMAGE_TAG)
	@echo "✅ 镜像推送完成"

docker-run:
	@echo ">>> 本地运行Docker容器..."
	docker run -p 8080:8080 --name $(APP_NAME) $(IMAGE_TAG)

docker-stop:
	@echo ">>> 停止Docker容器..."
	docker stop $(APP_NAME) || true
	docker rm $(APP_NAME) || true

# ============================================
# 部署命令
# ============================================
deploy:
	@echo ">>> 部署到K8s (staging)..."
	kubectl apply -f k8s/
	kubectl rollout status deployment/$(APP_NAME) -n ai-services

deploy-prod:
	@echo ">>> 部署到生产环境..."
	@read -p "确认部署到生产环境? (yes/no): " confirm && [ "$$confirm" = "yes" ]
	kubectl apply -f k8s/ --context production
	kubectl rollout status deployment/$(APP_NAME) -n ai-services --context production

rollback:
	@echo ">>> 回滚到上一版本..."
ifeq ($(OS),Windows_NT)
	powershell -ExecutionPolicy Bypass -File scripts/rollback.ps1
else
	./scripts/rollback.sh
endif

# ============================================
# MLOps命令
# ============================================
trigger-pipeline:
	@echo ">>> 触发SageMaker训练流水线..."
	aws sagemaker start-pipeline-execution \
		--pipeline-name ai-customer-service-pipeline \
		--pipeline-execution-display-name "manual-$(shell date +%Y%m%d%H%M%S)"
	@echo "✅ 流水线已触发"

check-pipeline:
	@echo ">>> 检查流水线状态..."
	aws sagemaker list-pipeline-executions \
		--pipeline-name ai-customer-service-pipeline \
		--max-results 5 \
		--query 'PipelineExecutionSummaries[*].[PipelineExecutionDisplayName,PipelineExecutionStatus,CreationTime]' \
		--output table

approve-model:
	@echo ">>> 审批模型上线..."
	@read -p "输入ModelPackageArn: " arn && \
	aws sagemaker update-model-package \
		--model-package-arn "$$arn" \
		--model-approval-status Approved
	@echo "✅ 模型已审批"

update-endpoint:
	@echo ">>> 更新SageMaker端点..."
	@read -p "端点名称 (baseline/challenger): " endpoint && \
	aws sagemaker update-endpoint \
		--endpoint-name "ai-cs-model-$$endpoint" \
		--endpoint-config-name "ai-cs-model-$$endpoint-config"
	@echo "✅ 端点更新中，请通过AWS控制台查看进度"

# ============================================
# A/B测试命令
# ============================================
ab-status:
	@echo ">>> A/B测试状态..."
	curl -s http://localhost:8080/api/v1/ab-test/config | jq

ab-traffic:
	@echo ">>> 调整A/B测试流量..."
	@read -p "挑战者流量占比 (0-100): " percent && \
	echo "请更新 application.yml 中的 challenger-traffic-percent: $$percent"

ab-test-user:
	@read -p "测试用户ID: " userId && \
	curl -s "http://localhost:8080/api/v1/ab-test/route/$$userId" | jq

# ============================================
# 监控命令
# ============================================
metrics:
	@echo ">>> 关键指标..."
	@curl -s http://localhost:8080/actuator/prometheus | grep -E "^ai_cs_" | head -50

logs:
	@echo ">>> 查看服务日志..."
	kubectl logs -f -l app=$(APP_NAME) -n ai-services --tail=100

logs-local:
	@echo ">>> 查看本地日志..."
	docker-compose logs -f app

health:
	@echo ">>> 健康检查..."
	curl -s http://localhost:8080/api/v1/health | jq

stats:
	@echo ">>> 实时统计..."
	curl -s http://localhost:8080/api/v1/stats | jq

# ============================================
# 清理
# ============================================
clean:
	@echo ">>> 清理构建产物..."
	cd spring-boot-service && mvn clean
	@echo "✅ 清理完成"

clean-all: clean docker-stop dev-down
	@echo ">>> 清理所有资源..."
	docker rmi $(IMAGE_TAG) || true
	@echo "✅ 全部清理完成"
