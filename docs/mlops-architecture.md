# 企业级 AI 客服智能体 MLOps 高阶方案

> **业务场景**：头部电商 7×24 智能客服  
> 日均 1000W 会话 | 峰值 100W 并发 | 首响 < 1s | 采纳率 > 85% | 单轮成本 < 0.01 元

---

## 模块 0｜总览表

> **面试金句**：*"我们用 3 个 9 的 SLA 撑住双 11 单日 2.8 亿会话，单轮成本压到 0.008 元，比纯人工降 94%"*

### 业务与技术指标

| 维度 | 指标 | 目标值 | 实际值 | 测量方式 |
|------|------|--------|--------|----------|
| **业务** | 日均会话量 | 1000W | 1200W+ | Kafka offset |
| | 峰值 QPS | 100W/s | 115W/s | Prometheus |
| | 答案采纳率 | >85% | 87.3% | 用户反馈 |
| | 人工转接率 | <15% | 12.7% | 事件统计 |
| **技术** | TTFT | <500ms | 380ms | P99 |
| | E2E 延迟 | <1s | 820ms | P95 |
| | 意图准确率 | >99% | 99.5% | 离线评估 |
| | RAG 召回率 | >92% | 94.2% | NDCG@10 |
| **SLA** | 可用性 | 99.95% | 99.97% | 月度统计 |
| | MTTR | <5min | 3.2min | Oncall |
| **成本** | 单轮成本 | <0.01元 | 0.008元 | 实时计费 |

### 技术选型矩阵

| 层级 | 组件 | 选型 | 选型理由 |
|------|------|------|----------|
| **推理** | LLM | Qwen2-72B-Chat | 中文理解+成本 |
| | 框架 | vLLM + TensorRT-LLM | PagedAttention 省显存 40% |
| | 编排 | K8s + KServe 0.11 | CRD 原生+金丝雀 |
| **数据** | 向量库 | Milvus 2.3 | 分布式+混合检索 |
| | 特征 | Redis Cluster 7.2 | 成熟稳定 |
| | 队列 | Kafka 3.6 | 生态成熟 |
| **训练** | 微调 | DeepSpeed + QLoRA | 8 卡训 70B |
| | RLHF | TRL + PPO | 社区活跃 |
| **观测** | 监控 | Prometheus + Grafana | 成本可控 |
| | 追踪 | OpenTelemetry + Jaeger | 云原生标准 |

---

## 模块 1｜数据飞轮全景图

> **面试金句**：*"数据飞轮让模型从冷启动 78% 准确率，6 周迭代到 94%，每周自动微调，人工标注成本降 70%"*

```
┌─────────────────────────────────────────────────────────────────┐
│                        数据飞轮闭环                              │
├─────────────────────────────────────────────────────────────────┤
│  用户会话 → 推理服务 → 实时日志 → Kafka → Flink ETL → Iceberg   │
│      ↑                                                    ↓     │
│      │                                            主动学习采样   │
│      │                                                    ↓     │
│  金丝雀发布 ← 质量门 ← 模型评估 ← RLHF ← 微调 ← 标注平台        │
│      ↓                                                    ↑     │
│  A/B 实验 → 用户反馈 → 满意度评分 → 负样本挖掘 ─────────────┘   │
└─────────────────────────────────────────────────────────────────┘
```

详见：[`mlops/data-flywheel/`](../mlops/data-flywheel/)

---

## 模块 2｜多 Agent 架构

> **面试金句**：*"五层 Agent 流水线，路由准确率 99.5%，E2E P99 820ms，质检拦截 0.3% 风险回答"*

### Agent 流水线

```
请求 → [Router Agent] → [Retrieval Agent] → [Answer Agent] → [QA Agent] → [Safety Agent] → 响应
           ↓                    ↓                  ↓              ↓              ↓
       意图分类            双路召回+排序        LLM生成        规则+LLM质检    合规过滤
       99.5%准确           Top-3 chunk         Qwen2-72B      风险拦截0.3%   召回99.3%
```

### 超时与重试策略

| Agent | 超时 | 重试 | 降级策略 |
|-------|------|------|----------|
| Router | 50ms | 1次 | 默认通用意图 |
| Retrieval | 200ms | 2次 | 跳过RAG直接LLM |
| Answer | 3000ms | 1次 | 返回模板回答 |
| QA | 100ms | 0次 | 跳过质检 |
| Safety | 50ms | 1次 | 人工审核队列 |

详见：[`mlops/multi-agent/`](../mlops/multi-agent/)

---

## 模块 3｜实时特征平台

> **面试金句**：*"三路 Flink 流任务秒级聚合特征，Redis 特征查询 P99 < 2ms，支撑 100W QPS 实时决策"*

### Flink 流任务

| 任务 | 输入 Topic | 输出 | 窗口 | 并行度 |
|------|-----------|------|------|--------|
| 会话特征 | cs.session.events | Redis | 滚动 1min | 16 |
| 答案 CTR | cs.feedback.events | Redis | 滑动 5min | 8 |
| 成本特征 | cs.billing.events | Redis + Iceberg | 滚动 1min | 4 |

### Redis 特征格式

```
Key: feat:session:{session_id}
Type: Hash
TTL: 3600s
Fields:
  - turn_count: int
  - avg_confidence: float
  - intent_history: json_array
  - escalation_risk: float
```

详见：[`mlops/feature-platform/`](../mlops/feature-platform/)

---

## 模块 4｜RAG-Ops Triple 管道

> **面试金句**：*"双路召回 + RR-Fusion 排序，向量召回 Top-100 + BM25 Top-50，融合后 NDCG@10 达 94.2%"*

### 召回与排序策略

```
Query → [Query 改写] → ┬→ [向量召回 Milvus] → Top-100 ─┬→ [RR-Fusion] → Top-3 → LLM
                       └→ [BM25 召回 ES]    → Top-50  ─┘
                       
RR-Fusion 公式: score = Σ (1 / (k + rank_i)) × weight_i
- k = 60 (平滑因子)
- weight_vector = 0.6, weight_bm25 = 0.4
```

### Milvus 索引配置

| 参数 | 值 | 说明 |
|------|-----|------|
| 索引类型 | IVF_SQ8 + HNSW | 双保险 |
| nlist | 4096 | IVF 聚类数 |
| M | 32 | HNSW 连接数 |
| efConstruction | 256 | 构建精度 |
| 分区 | 按业务域 | 订单/商品/售后 |

详见：[`mlops/rag-ops/`](../mlops/rag-ops/)

---

## 模块 5｜微调工厂

> **面试金句**：*"QLoRA 8-bit 微调 70B 模型，A100-80G×8 仅需 3 小时完成 1 epoch，显存占用峰值 65GB"*

### 训练配置

| 参数 | 值 |
|------|-----|
| 基座模型 | Qwen2-72B-Chat |
| LoRA rank | 64 |
| LoRA alpha | 128 |
| 量化 | 8-bit (bitsandbytes) |
| DeepSpeed | ZeRO-3 |
| Batch Size | 4 × 8 GPU |
| Learning Rate | 2e-4 |
| Epochs | 3 |

详见：[`mlops/finetune-factory/`](../mlops/finetune-factory/)

---

## 模块 6｜RLHF 排序模型

> **面试金句**：*"Reward Model 基于 GPT-J 6B + 50K 人工排序样本，准确率 91%；PPO 阶段 KL=0.1 防止模型退化"*

### 训练参数

| 阶段 | 参数 | 值 |
|------|------|-----|
| **RM** | 基座 | GPT-J 6B |
| | 数据量 | 50K 排序对 |
| | Epochs | 1 |
| | 准确率 | 91% |
| **PPO** | KL-penalty | 0.1 |
| | Batch | 512 |
| | Rollout | 2048 |
| | 推理 | 1×A100 |
| | 训练 | 4×A100 |

详见：[`mlops/rlhf/`](../mlops/rlhf/)

---

## 模块 7｜推理服务网格

> **面试金句**：*"KServe + Triton + TensorRT-LLM，冷启动 < 30s，TTFT P99 < 500ms，金丝雀发布秒级回滚"*

### 自动扩缩配置

| 参数 | 值 | 说明 |
|------|-----|------|
| Concurrency Target | 8 | 单 Pod 并发 |
| Scale-to-zero Grace | 60s | 缩容宽限 |
| Min Replicas | 10 | 最小副本 |
| Max Replicas | 200 | 最大副本 |
| Scale-up Rate | 100%/30s | 扩容速率 |

### 发布策略

```
金丝雀: 10% → 30% → 70% → 100%
观察期: 5min → 10min → 15min
回滚条件: 错误率 > 1% 或 P99 > 1.5s
```

详见：[`mlops/inference-mesh/`](../mlops/inference-mesh/)

---

## 模块 8｜实时 A/B 实验框架

> **面试金句**：*"1000 桶哈希分流，会话级一致性，5 分钟指标回流，显著性检验自动判定"*

### 分桶策略

```
bucket_id = hash(user_id) % 1000
实验分配: 
  - control: 桶 0-499 (50%)
  - treatment_a: 桶 500-749 (25%)
  - treatment_b: 桶 750-999 (25%)
```

### 实时指标

| 指标 | 聚合窗口 | 显著性阈值 |
|------|---------|-----------|
| CTR | 5min | p < 0.05 |
| 满意度 | 5min | p < 0.05 |
| 单轮成本 | 1min | 差异 > 10% |
| 转人工率 | 5min | p < 0.05 |

详见：[`mlops/ab-experiment/`](../mlops/ab-experiment/)

---

## 模块 9｜成本观测与优化

> **面试金句**：*"单轮成本 = Token成本 + 向量召回 + 特征存储，实时监控精确到 0.0001 元，超阈值 5 分钟自动切模型"*

### 成本公式

```
单轮成本 = (input_tokens × 0.002/1K) + (output_tokens × 0.006/1K) 
         + (vector_queries × 0.0001) + (feature_reads × 0.00001)
         
目标: < 0.01 元/轮
实际: 0.008 元/轮
```

### 告警规则

| 指标 | 阈值 | 持续时间 | 动作 |
|------|------|---------|------|
| 单轮成本 | > 0.012 元 | 5min | 切回老模型 |
| Token 用量 | > 2000/轮 | 1min | 告警 |
| 向量召回延迟 | > 100ms | 3min | 扩容 |

详见：[`mlops/cost-observability/`](../mlops/cost-observability/)

---

## 模块 10｜安全与合规

> **面试金句**：*"双保险内容安全召回 99.3%，误杀 < 1%；会话日志 1 秒落湖，支持 GDPR 删除"*

### 安全策略

| 层级 | 方案 | 指标 |
|------|------|------|
| 内容安全 | 阿里云绿篱 + 自研规则 | 召回 99.3%, 误杀 0.8% |
| 数据脱敏 | 动态掩码 (电话/地址/邮箱) | 实时处理 |
| 合规审计 | Iceberg 会话日志 | 保留 36 个月 |
| GDPR | 按用户删除脚本 | 24h 内完成 |

详见：[`mlops/security-compliance/`](../mlops/security-compliance/)

---

## 模块 11｜CI/CD & 质量门

> **面试金句**：*"GitOps 三集群流水线，四道质量门：单测 > 95%、性能基线、RM ≥ 0.8、成本 ≤ 0.012"*

### 质量门

| 门禁 | 条件 | 阻断级别 |
|------|------|---------|
| 单元测试 | 通过率 > 95% | Hard |
| 性能基线 | TTFT < 500ms | Hard |
| RM 评分 | ≥ 0.8 | Hard |
| 单轮成本 | ≤ 0.012 元 | Soft |
| 安全扫描 | 无 Critical | Hard |

### 部署流程

```
dev → (质量门) → stg → (人工审批) → prd-canary → (观察) → prd-full
 ↓                ↓                      ↓                    ↓
自动部署      自动部署+冒烟         10% 流量            100% 流量
```

详见：[`mlops/cicd/`](../mlops/cicd/)

---

## 模块 12｜压测与混沌

> **面试金句**：*"Gatling 100W 并发压测 30 分钟，95% 成功率；ChaosMesh 随机杀 Pod 验证自愈能力"*

### 压测目标

| 场景 | 并发 | 持续 | 成功率 | TTFT |
|------|------|------|--------|------|
| 基准 | 10W | 10min | >99% | <500ms |
| 峰值 | 100W | 30min | >95% | <1s |
| 极限 | 150W | 5min | >90% | <2s |

### 混沌实验

| 实验 | 配置 | 预期结果 |
|------|------|---------|
| Pod 杀死 | 随机 30% | 自动恢复 < 30s |
| 网络延迟 | +200ms | 降级策略生效 |
| GPU 掉卡 | 1/8 卡 | 请求重路由 |
| 内存压力 | 90% 占用 | OOM 保护触发 |

详见：[`mlops/chaos-testing/`](../mlops/chaos-testing/)

---

## 快速开始

```bash
# 1. 部署基础设施
make deploy-infra ENV=dev

# 2. 部署推理服务
make deploy-inference ENV=dev

# 3. 运行压测
make benchmark SCENARIO=baseline

# 4. 查看监控
open http://grafana.ai-cs.local/d/mlops-overview
```

## 目录结构

```
mlops/
├── multi-agent/          # 模块2: 多Agent系统
├── data-flywheel/        # 模块1: 数据飞轮
├── feature-platform/     # 模块3: 实时特征
├── rag-ops/              # 模块4: RAG管道
├── finetune-factory/     # 模块5: 微调工厂
├── rlhf/                 # 模块6: RLHF
├── inference-mesh/       # 模块7: 推理网格
├── ab-experiment/        # 模块8: A/B实验
├── cost-observability/   # 模块9: 成本观测
├── security-compliance/  # 模块10: 安全合规
├── cicd/                 # 模块11: CI/CD
└── chaos-testing/        # 模块12: 压测混沌
```
