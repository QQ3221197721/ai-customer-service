<#
.SYNOPSIS
    AI Customer Service - 回滚脚本
.DESCRIPTION
    支持服务回滚和SageMaker端点回滚，实现故障回滚时间<5分钟
.PARAMETER Action
    操作类型: service (服务回滚), endpoint (端点回滚), ab-test (A/B测试回滚)
.PARAMETER Target
    回滚目标: previous (上一版本), specific (指定版本)
.PARAMETER Version
    指定版本号 (当Target为specific时需要)
.EXAMPLE
    .\rollback.ps1 -Action service -Target previous
    .\rollback.ps1 -Action endpoint -Target specific -Version v1.0.0
#>

param(
    [Parameter(Mandatory=$false)]
    [ValidateSet("service", "endpoint", "ab-test", "all")]
    [string]$Action = "service",
    
    [Parameter(Mandatory=$false)]
    [ValidateSet("previous", "specific")]
    [string]$Target = "previous",
    
    [Parameter(Mandatory=$false)]
    [string]$Version = "",
    
    [Parameter(Mandatory=$false)]
    [string]$Namespace = "ai-services",
    
    [Parameter(Mandatory=$false)]
    [switch]$DryRun,
    
    [Parameter(Mandatory=$false)]
    [switch]$Force
)

# ============================================
# 配置
# ============================================
$ErrorActionPreference = "Stop"
$AppName = "ai-customer-service"
$AwsRegion = "ap-northeast-1"
$BaselineEndpoint = "ai-cs-model-baseline"
$ChallengerEndpoint = "ai-cs-model-challenger"
$StartTime = Get-Date

# ============================================
# 工具函数
# ============================================
function Write-Info { param($msg) Write-Host "[INFO] $msg" -ForegroundColor Cyan }
function Write-Success { param($msg) Write-Host "[SUCCESS] $msg" -ForegroundColor Green }
function Write-Warning { param($msg) Write-Host "[WARNING] $msg" -ForegroundColor Yellow }
function Write-Error { param($msg) Write-Host "[ERROR] $msg" -ForegroundColor Red }

function Get-ElapsedTime {
    $elapsed = (Get-Date) - $StartTime
    return "{0:mm}分{0:ss}秒" -f $elapsed
}

function Confirm-Action {
    param([string]$Message)
    if ($Force) { return $true }
    $response = Read-Host "$Message (yes/no)"
    return $response -eq "yes"
}

# ============================================
# Kubernetes 服务回滚
# ============================================
function Invoke-ServiceRollback {
    Write-Info "开始服务回滚..."
    
    if ($Target -eq "previous") {
        Write-Info "回滚到上一版本..."
        
        # 获取当前Revision
        $currentRevision = kubectl rollout history deployment/$AppName -n $Namespace | 
            Select-String "^\d+" | Select-Object -Last 1
        Write-Info "当前Revision: $currentRevision"
        
        if ($DryRun) {
            Write-Info "[DRY-RUN] kubectl rollout undo deployment/$AppName -n $Namespace"
        } else {
            kubectl rollout undo deployment/$AppName -n $Namespace
            
            # 等待回滚完成
            Write-Info "等待回滚完成..."
            kubectl rollout status deployment/$AppName -n $Namespace --timeout=180s
        }
    }
    elseif ($Target -eq "specific" -and $Version) {
        Write-Info "回滚到指定版本: $Version"
        
        # 查找指定版本的Revision
        $history = kubectl rollout history deployment/$AppName -n $Namespace --output=json | ConvertFrom-Json
        
        if ($DryRun) {
            Write-Info "[DRY-RUN] kubectl set image deployment/$AppName app=...:$Version -n $Namespace"
        } else {
            # 更新镜像版本
            $imageRepo = "ACCOUNT_ID.dkr.ecr.$AwsRegion.amazonaws.com/$AppName"
            kubectl set image deployment/$AppName app="$imageRepo`:$Version" -n $Namespace
            
            # 等待部署完成
            Write-Info "等待部署完成..."
            kubectl rollout status deployment/$AppName -n $Namespace --timeout=180s
        }
    }
    else {
        Write-Error "无效的回滚目标或缺少版本号"
        return $false
    }
    
    Write-Success "服务回滚完成! 耗时: $(Get-ElapsedTime)"
    return $true
}

# ============================================
# SageMaker 端点回滚
# ============================================
function Invoke-EndpointRollback {
    Write-Info "开始SageMaker端点回滚..."
    
    # 获取端点当前配置
    $endpoints = @($BaselineEndpoint, $ChallengerEndpoint)
    
    foreach ($endpoint in $endpoints) {
        Write-Info "检查端点: $endpoint"
        
        try {
            $endpointInfo = aws sagemaker describe-endpoint `
                --endpoint-name $endpoint `
                --region $AwsRegion `
                --output json | ConvertFrom-Json
            
            $currentConfig = $endpointInfo.EndpointConfigName
            Write-Info "  当前配置: $currentConfig"
            
            # 列出可用的端点配置
            $configs = aws sagemaker list-endpoint-configs `
                --name-contains $endpoint `
                --region $AwsRegion `
                --sort-by CreationTime `
                --sort-order Descending `
                --max-results 5 `
                --output json | ConvertFrom-Json
            
            if ($configs.EndpointConfigs.Count -gt 1) {
                Write-Info "  可用配置:"
                for ($i = 0; $i -lt $configs.EndpointConfigs.Count; $i++) {
                    $config = $configs.EndpointConfigs[$i]
                    $marker = if ($config.EndpointConfigName -eq $currentConfig) { " (当前)" } else { "" }
                    Write-Host "    [$i] $($config.EndpointConfigName)$marker"
                }
                
                if ($Target -eq "previous" -and -not $DryRun) {
                    # 回滚到上一个配置
                    $previousConfig = $configs.EndpointConfigs | 
                        Where-Object { $_.EndpointConfigName -ne $currentConfig } | 
                        Select-Object -First 1
                    
                    if ($previousConfig) {
                        Write-Info "  回滚到: $($previousConfig.EndpointConfigName)"
                        
                        aws sagemaker update-endpoint `
                            --endpoint-name $endpoint `
                            --endpoint-config-name $previousConfig.EndpointConfigName `
                            --region $AwsRegion
                        
                        Write-Info "  端点更新中，请通过AWS控制台查看进度..."
                    }
                }
            }
            else {
                Write-Warning "  只有一个配置，无法回滚"
            }
        }
        catch {
            Write-Warning "  端点 $endpoint 不存在或无法访问"
        }
    }
    
    Write-Success "端点回滚操作已提交! 耗时: $(Get-ElapsedTime)"
    return $true
}

# ============================================
# A/B测试紧急回滚 - 将流量全部切回基线模型
# ============================================
function Invoke-ABTestRollback {
    Write-Info "开始A/B测试紧急回滚..."
    Write-Info "将所有流量切回基线模型..."
    
    # 方案1: 通过ConfigMap更新
    $configPatch = @{
        data = @{
            AB_TEST_ENABLED = "false"
            AB_TEST_CHALLENGER_TRAFFIC_PERCENT = "0"
        }
    } | ConvertTo-Json -Compress
    
    if ($DryRun) {
        Write-Info "[DRY-RUN] kubectl patch configmap ai-cs-config -n $Namespace -p '$configPatch'"
    } else {
        kubectl patch configmap ai-cs-config -n $Namespace -p $configPatch
        
        # 重启Pod以应用新配置
        Write-Info "重启Pod以应用配置..."
        kubectl rollout restart deployment/$AppName -n $Namespace
        kubectl rollout status deployment/$AppName -n $Namespace --timeout=180s
    }
    
    Write-Success "A/B测试已回滚，流量已全部切回基线模型! 耗时: $(Get-ElapsedTime)"
    return $true
}

# ============================================
# 全量回滚
# ============================================
function Invoke-FullRollback {
    Write-Info "开始全量回滚..."
    
    if (-not (Confirm-Action "确认执行全量回滚? 这将回滚服务、端点和A/B测试配置")) {
        Write-Warning "回滚已取消"
        return $false
    }
    
    $results = @()
    
    # 1. A/B测试回滚 (最快，优先执行)
    Write-Info "Step 1/3: A/B测试回滚"
    $results += Invoke-ABTestRollback
    
    # 2. 服务回滚
    Write-Info "Step 2/3: 服务回滚"
    $results += Invoke-ServiceRollback
    
    # 3. 端点回滚 (耗时较长，最后执行)
    Write-Info "Step 3/3: 端点回滚"
    $results += Invoke-EndpointRollback
    
    if ($results -contains $false) {
        Write-Warning "部分回滚操作失败，请检查日志"
    } else {
        Write-Success "全量回滚完成! 总耗时: $(Get-ElapsedTime)"
    }
    
    return -not ($results -contains $false)
}

# ============================================
# 回滚前健康检查
# ============================================
function Test-PreRollbackHealth {
    Write-Info "执行回滚前检查..."
    
    # 检查kubectl连接
    try {
        $null = kubectl get ns $Namespace 2>$null
        Write-Info "  Kubernetes连接: OK"
    }
    catch {
        Write-Error "  无法连接Kubernetes集群"
        return $false
    }
    
    # 检查当前服务状态
    $deployment = kubectl get deployment $AppName -n $Namespace -o json | ConvertFrom-Json
    $replicas = $deployment.status.readyReplicas
    Write-Info "  当前Ready副本数: $replicas"
    
    # 检查AWS凭证
    try {
        $null = aws sts get-caller-identity 2>$null
        Write-Info "  AWS凭证: OK"
    }
    catch {
        Write-Warning "  AWS凭证无效，端点回滚将不可用"
    }
    
    return $true
}

# ============================================
# 主流程
# ============================================
function Main {
    Write-Host ""
    Write-Host "============================================" -ForegroundColor Magenta
    Write-Host "  AI Customer Service - 回滚脚本" -ForegroundColor Magenta
    Write-Host "============================================" -ForegroundColor Magenta
    Write-Host ""
    
    Write-Info "操作: $Action"
    Write-Info "目标: $Target"
    if ($Version) { Write-Info "版本: $Version" }
    if ($DryRun) { Write-Warning "DRY-RUN模式，不会执行实际操作" }
    Write-Host ""
    
    # 回滚前检查
    if (-not (Test-PreRollbackHealth)) {
        Write-Error "回滚前检查失败，请解决问题后重试"
        exit 1
    }
    
    # 执行回滚
    $success = switch ($Action) {
        "service"  { Invoke-ServiceRollback }
        "endpoint" { Invoke-EndpointRollback }
        "ab-test"  { Invoke-ABTestRollback }
        "all"      { Invoke-FullRollback }
    }
    
    # 输出回滚后状态
    if ($success -and -not $DryRun) {
        Write-Host ""
        Write-Info "回滚后状态:"
        kubectl get pods -n $Namespace -l app=$AppName
    }
    
    Write-Host ""
    if ($success) {
        Write-Success "回滚操作完成!"
    } else {
        Write-Error "回滚操作失败!"
        exit 1
    }
}

# 执行主流程
Main
