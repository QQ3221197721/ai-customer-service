package com.ecommerce.aics.agent;

import com.ecommerce.aics.agent.grpc.*;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Agent 编排器 - 五层流水线核心实现
 * 
 * 流水线: Router → Retrieval → Answer → QA → Safety
 * 
 * 超时策略:
 * - Router: 50ms, 1次重试, 降级为通用意图
 * - Retrieval: 200ms, 2次重试, 跳过RAG
 * - Answer: 3000ms, 1次重试, 返回模板
 * - QA: 100ms, 0次重试, 跳过质检
 * - Safety: 50ms, 1次重试, 进人工审核
 */
@Slf4j
@Service
public class AgentOrchestrator {

    private final RouterAgentGrpc.RouterAgentFutureStub routerStub;
    private final RetrievalAgentGrpc.RetrievalAgentFutureStub retrievalStub;
    private final AnswerAgentGrpc.AnswerAgentFutureStub answerStub;
    private final QAAgentGrpc.QAAgentFutureStub qaStub;
    private final SafetyAgentGrpc.SafetyAgentFutureStub safetyStub;
    private final MeterRegistry meterRegistry;
    private final Tracer tracer;

    // 超时配置 (ms)
    private static final long ROUTER_TIMEOUT = 50;
    private static final long RETRIEVAL_TIMEOUT = 200;
    private static final long ANSWER_TIMEOUT = 3000;
    private static final long QA_TIMEOUT = 100;
    private static final long SAFETY_TIMEOUT = 50;

    public AgentOrchestrator(
            AgentChannelConfig channelConfig,
            MeterRegistry meterRegistry,
            Tracer tracer) {
        this.meterRegistry = meterRegistry;
        this.tracer = tracer;

        // 初始化 gRPC channels
        ManagedChannel routerChannel = createChannel(channelConfig.getRouterHost(), channelConfig.getRouterPort());
        ManagedChannel retrievalChannel = createChannel(channelConfig.getRetrievalHost(), channelConfig.getRetrievalPort());
        ManagedChannel answerChannel = createChannel(channelConfig.getAnswerHost(), channelConfig.getAnswerPort());
        ManagedChannel qaChannel = createChannel(channelConfig.getQaHost(), channelConfig.getQaPort());
        ManagedChannel safetyChannel = createChannel(channelConfig.getSafetyHost(), channelConfig.getSafetyPort());

        this.routerStub = RouterAgentGrpc.newFutureStub(routerChannel);
        this.retrievalStub = RetrievalAgentGrpc.newFutureStub(retrievalChannel);
        this.answerStub = AnswerAgentGrpc.newFutureStub(answerChannel);
        this.qaStub = QAAgentGrpc.newFutureStub(qaChannel);
        this.safetyStub = SafetyAgentGrpc.newFutureStub(safetyChannel);
    }

    private ManagedChannel createChannel(String host, int port) {
        return ManagedChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .maxInboundMessageSize(16 * 1024 * 1024)
                .keepAliveTime(30, TimeUnit.SECONDS)
                .keepAliveTimeout(10, TimeUnit.SECONDS)
                .build();
    }

    /**
     * 端到端处理用户请求
     */
    public OrchestratorResponse process(OrchestratorRequest request) {
        Span span = tracer.spanBuilder("agent.orchestrator.process").startSpan();
        try (Scope scope = span.makeCurrent()) {
            long startTime = System.currentTimeMillis();
            AgentMetrics.Builder metricsBuilder = AgentMetrics.newBuilder();

            RequestHeader header = request.getHeader();
            String query = request.getQuery();

            // Step 1: Router Agent - 意图分类
            RouterResponse routerResponse = invokeRouter(header, query, request.getContextMap());
            metricsBuilder.setRouterLatencyMs(routerResponse.getLatencyMs());

            // 检查是否需要转人工
            if (routerResponse.getNeedEscalation()) {
                return buildEscalationResponse(routerResponse, metricsBuilder, startTime);
            }

            // Step 2: Retrieval Agent - 知识检索 (如果需要)
            List<RetrievedChunk> chunks = List.of();
            if (routerResponse.getNeedRetrieval()) {
                RetrievalResponse retrievalResponse = invokeRetrieval(
                        header, query, routerResponse.getIntentCategory());
                chunks = retrievalResponse.getChunksList();
                metricsBuilder.setRetrievalLatencyMs(retrievalResponse.getLatencyMs());
            }

            // Step 3: Answer Agent - LLM生成回答
            AnswerResponse answerResponse = invokeAnswer(
                    header, query, routerResponse.getIntentCategory(), 
                    chunks, request.getHistoryList());
            metricsBuilder.setAnswerLatencyMs(answerResponse.getTotalLatencyMs())
                    .setInputTokens(answerResponse.getInputTokens())
                    .setOutputTokens(answerResponse.getOutputTokens())
                    .setModelVersion(answerResponse.getModelVersion());

            String answer = answerResponse.getAnswer();

            // Step 4: QA Agent - 质量检查
            QAResponse qaResponse = invokeQA(header, query, answer, 
                    routerResponse.getIntentCategory(), chunks);
            metricsBuilder.setQaLatencyMs(qaResponse.getLatencyMs());

            if (!qaResponse.getPassed() && !qaResponse.getRevisedAnswer().isEmpty()) {
                answer = qaResponse.getRevisedAnswer();
            }

            // Step 5: Safety Agent - 安全合规
            SafetyResponse safetyResponse = invokeSafety(header, query, answer, header.getUserId());
            metricsBuilder.setSafetyLatencyMs(safetyResponse.getLatencyMs());

            if (!safetyResponse.getPassed()) {
                if (safetyResponse.getNeedManualReview()) {
                    return buildManualReviewResponse(metricsBuilder, startTime);
                }
                answer = safetyResponse.getSanitizedAnswer();
            }

            // 构建最终响应
            long totalLatency = System.currentTimeMillis() - startTime;
            metricsBuilder.setTotalLatencyMs(totalLatency);

            recordMetrics(metricsBuilder.build());

            return OrchestratorResponse.newBuilder()
                    .setAnswer(answer)
                    .setIntentCategory(routerResponse.getIntentCategory())
                    .setConfidence(answerResponse.getConfidence())
                    .setNeedEscalation(false)
                    .addAllQuickActions(generateQuickActions(routerResponse.getIntentCategory()))
                    .setMetrics(metricsBuilder.build())
                    .build();

        } catch (Exception e) {
            span.recordException(e);
            log.error("Agent orchestration failed", e);
            return buildFallbackResponse();
        } finally {
            span.end();
        }
    }

    // ========== Agent 调用方法 ==========

    private RouterResponse invokeRouter(RequestHeader header, String query, 
                                        java.util.Map<String, String> context) {
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            RouterRequest request = RouterRequest.newBuilder()
                    .setHeader(header)
                    .setQuery(query)
                    .putAllContext(context)
                    .build();

            return routerStub.withDeadlineAfter(ROUTER_TIMEOUT, TimeUnit.MILLISECONDS)
                    .classifyIntent(request)
                    .get();
        } catch (Exception e) {
            log.warn("Router agent failed, using fallback", e);
            // 降级: 返回通用意图
            return RouterResponse.newBuilder()
                    .setIntentCategory("general")
                    .setConfidence(0.5f)
                    .setNeedRetrieval(true)
                    .build();
        } finally {
            sample.stop(Timer.builder("agent.router.latency").register(meterRegistry));
        }
    }

    private RetrievalResponse invokeRetrieval(RequestHeader header, String query, 
                                              String intentCategory) {
        Timer.Sample sample = Timer.start(meterRegistry);
        int retries = 2;
        Exception lastException = null;

        while (retries > 0) {
            try {
                RetrievalRequest request = RetrievalRequest.newBuilder()
                        .setHeader(header)
                        .setQuery(query)
                        .setIntentCategory(intentCategory)
                        .setTopK(10)
                        .build();

                return retrievalStub.withDeadlineAfter(RETRIEVAL_TIMEOUT, TimeUnit.MILLISECONDS)
                        .retrieve(request)
                        .get();
            } catch (Exception e) {
                lastException = e;
                retries--;
                log.warn("Retrieval agent failed, retries left: {}", retries);
            }
        }

        log.error("Retrieval agent failed after all retries", lastException);
        sample.stop(Timer.builder("agent.retrieval.latency").tag("status", "fallback").register(meterRegistry));
        // 降级: 返回空结果，跳过RAG
        return RetrievalResponse.newBuilder().build();
    }

    private AnswerResponse invokeAnswer(RequestHeader header, String query,
                                        String intentCategory, List<RetrievedChunk> chunks,
                                        List<ConversationTurn> history) {
        Timer.Sample sample = Timer.start(meterRegistry);
        try {
            AnswerRequest request = AnswerRequest.newBuilder()
                    .setHeader(header)
                    .setQuery(query)
                    .setIntentCategory(intentCategory)
                    .addAllContextChunks(chunks)
                    .addAllHistory(history)
                    .setConfig(GenerationConfig.newBuilder()
                            .setTemperature(0.7f)
                            .setTopP(0.9f)
                            .setMaxTokens(512)
                            .build())
                    .build();

            return answerStub.withDeadlineAfter(ANSWER_TIMEOUT, TimeUnit.MILLISECONDS)
                    .generate(request)
                    .get();
        } catch (Exception e) {
            log.error("Answer agent failed, using template", e);
            // 降级: 返回模板回答
            return AnswerResponse.newBuilder()
                    .setAnswer("非常抱歉，系统正在处理中，请稍候或联系人工客服。")
                    .setConfidence(0.0f)
                    .setModelVersion("fallback")
                    .build();
        } finally {
            sample.stop(Timer.builder("agent.answer.latency").register(meterRegistry));
        }
    }

    private QAResponse invokeQA(RequestHeader header, String query, String answer,
                                String intentCategory, List<RetrievedChunk> chunks) {
        try {
            QARequest request = QARequest.newBuilder()
                    .setHeader(header)
                    .setQuery(query)
                    .setAnswer(answer)
                    .setIntentCategory(intentCategory)
                    .addAllContextChunks(chunks)
                    .build();

            return qaStub.withDeadlineAfter(QA_TIMEOUT, TimeUnit.MILLISECONDS)
                    .check(request)
                    .get();
        } catch (Exception e) {
            log.warn("QA agent failed, skipping", e);
            // 降级: 跳过质检
            return QAResponse.newBuilder()
                    .setPassed(true)
                    .setQualityScore(0.5f)
                    .build();
        }
    }

    private SafetyResponse invokeSafety(RequestHeader header, String query, 
                                        String answer, String userId) {
        try {
            SafetyRequest request = SafetyRequest.newBuilder()
                    .setHeader(header)
                    .setQuery(query)
                    .setAnswer(answer)
                    .setUserId(userId)
                    .build();

            return safetyStub.withDeadlineAfter(SAFETY_TIMEOUT, TimeUnit.MILLISECONDS)
                    .audit(request)
                    .get();
        } catch (Exception e) {
            log.warn("Safety agent failed, flagging for review", e);
            // 降级: 标记为需要人工审核
            return SafetyResponse.newBuilder()
                    .setPassed(false)
                    .setNeedManualReview(true)
                    .build();
        }
    }

    // ========== 辅助方法 ==========

    private OrchestratorResponse buildEscalationResponse(
            RouterResponse routerResponse, AgentMetrics.Builder metricsBuilder, long startTime) {
        metricsBuilder.setTotalLatencyMs(System.currentTimeMillis() - startTime);
        return OrchestratorResponse.newBuilder()
                .setAnswer("正在为您转接人工客服，请稍候...")
                .setIntentCategory(routerResponse.getIntentCategory())
                .setNeedEscalation(true)
                .setEscalationReason(routerResponse.getEscalationReason())
                .setMetrics(metricsBuilder.build())
                .build();
    }

    private OrchestratorResponse buildManualReviewResponse(
            AgentMetrics.Builder metricsBuilder, long startTime) {
        metricsBuilder.setTotalLatencyMs(System.currentTimeMillis() - startTime);
        return OrchestratorResponse.newBuilder()
                .setAnswer("您的问题已记录，我们会尽快回复您。")
                .setNeedEscalation(true)
                .setEscalationReason("需要人工审核")
                .setMetrics(metricsBuilder.build())
                .build();
    }

    private OrchestratorResponse buildFallbackResponse() {
        return OrchestratorResponse.newBuilder()
                .setAnswer("非常抱歉，系统暂时无法处理您的请求，请稍后重试或联系人工客服。")
                .setNeedEscalation(true)
                .setEscalationReason("系统异常")
                .build();
    }

    private List<QuickAction> generateQuickActions(String intentCategory) {
        return switch (intentCategory) {
            case "order" -> List.of(
                    QuickAction.newBuilder()
                            .setActionType("view_order")
                            .setLabel("查看订单")
                            .setActionUrl("/orders")
                            .build(),
                    QuickAction.newBuilder()
                            .setActionType("track")
                            .setLabel("物流查询")
                            .setActionUrl("/track")
                            .build());
            case "refund" -> List.of(
                    QuickAction.newBuilder()
                            .setActionType("apply_refund")
                            .setLabel("申请退款")
                            .setActionUrl("/refund/apply")
                            .build());
            default -> List.of();
        };
    }

    private void recordMetrics(AgentMetrics metrics) {
        meterRegistry.counter("agent.requests.total",
                "model_version", metrics.getModelVersion(),
                "ab_group", metrics.getAbTestGroup()).increment();

        meterRegistry.timer("agent.e2e.latency")
                .record(metrics.getTotalLatencyMs(), TimeUnit.MILLISECONDS);
    }
}
