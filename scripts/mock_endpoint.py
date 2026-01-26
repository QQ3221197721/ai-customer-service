"""
Mock SageMaker Endpoint
用于本地开发和测试，模拟AI模型推理响应
"""
from flask import Flask, request, jsonify
import random
import time

app = Flask(__name__)

# 意图分类映射
INTENTS = {
    "订单": ("order", ["delivery", "status", "cancel", "modify"]),
    "发货": ("order", ["delivery"]),
    "退款": ("refund", ["apply", "status", "dispute"]),
    "退货": ("refund", ["return"]),
    "商品": ("product", ["inquiry", "recommendation", "complaint"]),
    "投诉": ("complaint", ["service", "quality", "delivery"]),
    "价格": ("product", ["price_inquiry", "price_match"]),
    "优惠": ("promotion", ["coupon", "discount"]),
}

# 预设回复模板
REPLIES = {
    "order": {
        "delivery": "您好，您的订单正在配送中，预计{days}天内送达。您可以在订单详情页查看实时物流信息。",
        "status": "您好，您的订单当前状态为{status}。如有疑问，请提供订单号以便进一步查询。",
        "cancel": "您好，如需取消订单，请在订单详情页点击"取消订单"按钮。已发货订单需申请退货退款。",
        "modify": "您好，订单修改需在发货前进行。请问您需要修改什么内容？"
    },
    "refund": {
        "apply": "您好，退款申请已提交，预计{days}个工作日内处理完成。退款将原路返回至您的支付账户。",
        "status": "您好，您的退款正在处理中，请耐心等待。",
        "dispute": "非常抱歉给您带来不便。您的问题我们已记录，将安排专人跟进处理。",
        "return": "您好，退货申请已提交。请在7天内将商品寄回，我们收到商品后会尽快处理退款。"
    },
    "product": {
        "inquiry": "您好，关于这款商品的详细信息，您可以在商品详情页查看。还有什么需要了解的吗？",
        "recommendation": "根据您的浏览记录，为您推荐以下商品...",
        "complaint": "非常抱歉商品未能达到您的预期。请问具体是什么问题？我们会尽力帮您解决。",
        "price_inquiry": "您好，该商品当前售价为显示价格，如有优惠活动会在商品页面标注。"
    },
    "complaint": {
        "service": "非常抱歉给您带来不好的体验。我们会认真处理您的反馈，并改进服务质量。",
        "quality": "非常抱歉商品质量未达到您的预期。您可以申请退换货，我们会尽快处理。",
        "delivery": "非常抱歉配送过程中给您带来不便。我们已记录您的问题，会与物流公司沟通改进。"
    },
    "promotion": {
        "coupon": "您好，当前可用优惠券可在"我的优惠券"页面查看。部分商品可能有使用限制。",
        "discount": "您好，当前促销活动可在首页或商品详情页查看。活动商品数量有限，建议尽早下单。"
    }
}

DEFAULT_REPLY = "您好，我是AI客服助手。请问有什么可以帮助您的？"


def classify_intent(text):
    """简单的意图分类"""
    for keyword, (category, sub_categories) in INTENTS.items():
        if keyword in text:
            sub_category = random.choice(sub_categories)
            return category, sub_category
    return "general", "inquiry"


def generate_reply(category, sub_category):
    """生成回复"""
    if category in REPLIES and sub_category in REPLIES[category]:
        template = REPLIES[category][sub_category]
        # 替换占位符
        return template.format(
            days=random.randint(1, 3),
            status=random.choice(["待发货", "已发货", "配送中"])
        )
    return DEFAULT_REPLY


def get_sentiment(text):
    """简单的情感分析"""
    negative_words = ["投诉", "差评", "垃圾", "骗子", "退款", "问题", "不满"]
    positive_words = ["感谢", "满意", "好评", "推荐", "喜欢"]
    
    for word in negative_words:
        if word in text:
            return "negative"
    for word in positive_words:
        if word in text:
            return "positive"
    return "neutral"


@app.route('/invocations', methods=['POST'])
def invoke():
    """模拟SageMaker端点推理"""
    # 模拟处理延迟
    time.sleep(random.uniform(0.1, 0.3))
    
    data = request.get_json()
    text = data.get('text', '')
    
    # 意图分类
    intent_category, intent_sub_category = classify_intent(text)
    
    # 生成回复
    reply = generate_reply(intent_category, intent_sub_category)
    
    # 计算置信度 (模拟)
    confidence = random.uniform(0.7, 0.98)
    
    # 情感分析
    sentiment = get_sentiment(text)
    
    response = {
        "reply": reply,
        "intent_category": intent_category,
        "intent_sub_category": intent_sub_category,
        "confidence": round(confidence, 4),
        "sentiment": sentiment
    }
    
    return jsonify(response)


@app.route('/ping', methods=['GET'])
def ping():
    """健康检查"""
    return jsonify({"status": "healthy"})


@app.route('/', methods=['GET'])
def index():
    """根路径"""
    return jsonify({
        "service": "Mock SageMaker Endpoint",
        "version": "1.0.0",
        "endpoints": {
            "POST /invocations": "模型推理",
            "GET /ping": "健康检查"
        }
    })


if __name__ == '__main__':
    print("Starting Mock SageMaker Endpoint on port 8081...")
    app.run(host='0.0.0.0', port=8081, debug=True)
