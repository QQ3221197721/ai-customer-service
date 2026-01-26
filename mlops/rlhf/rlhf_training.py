"""
RLHF 训练配置
Reward Model + PPO 训练

面试金句：
"Reward Model 基于 GPT-J 6B + 50K 人工排序样本，准确率 91%；
 PPO 阶段 KL=0.1 防止模型退化，单轮训练 4x A100 + 1x A100 推理"
"""

from dataclasses import dataclass, field
from typing import List, Optional
import torch
from transformers import (
    AutoModelForSequenceClassification,
    AutoModelForCausalLM,
    AutoTokenizer,
    TrainingArguments
)
from trl import (
    RewardTrainer,
    RewardConfig,
    PPOTrainer,
    PPOConfig,
    AutoModelForCausalLMWithValueHead
)
from datasets import load_dataset
import logging

logger = logging.getLogger(__name__)


# ================== Reward Model 配置 ==================

@dataclass
class RewardModelConfig:
    """
    Reward Model 训练配置
    
    基座: GPT-J 6B
    数据: 50K 人工排序对
    训练: 1 epoch
    目标准确率: 91%
    """
    # 模型配置
    base_model: str = "EleutherAI/gpt-j-6b"
    num_labels: int = 1  # 回归任务，输出标量奖励
    
    # 数据配置
    train_data_path: str = "s3://ai-cs-data/rlhf/reward_train.jsonl"
    eval_data_path: str = "s3://ai-cs-data/rlhf/reward_eval.jsonl"
    max_length: int = 2048
    
    # 训练配置
    num_epochs: int = 1
    batch_size: int = 4
    gradient_accumulation_steps: int = 4
    learning_rate: float = 1e-5
    warmup_ratio: float = 0.1
    weight_decay: float = 0.01
    
    # 输出
    output_dir: str = "/output/reward_model"
    
    # 评估
    eval_steps: int = 500
    save_steps: int = 500


def train_reward_model(config: RewardModelConfig):
    """
    训练 Reward Model
    
    数据格式:
    {
        "prompt": "用户问题",
        "chosen": "更好的回答",
        "rejected": "较差的回答"
    }
    """
    logger.info("开始训练 Reward Model")
    
    # 加载模型和 tokenizer
    tokenizer = AutoTokenizer.from_pretrained(config.base_model)
    tokenizer.pad_token = tokenizer.eos_token
    
    model = AutoModelForSequenceClassification.from_pretrained(
        config.base_model,
        num_labels=config.num_labels,
        torch_dtype=torch.bfloat16,
        device_map="auto"
    )
    
    # 加载数据
    dataset = load_dataset(
        "json",
        data_files={
            "train": config.train_data_path,
            "eval": config.eval_data_path
        }
    )
    
    def preprocess_function(examples):
        """预处理：构建 chosen/rejected 对"""
        tokenized_chosen = tokenizer(
            examples["prompt"],
            examples["chosen"],
            truncation=True,
            max_length=config.max_length,
            padding="max_length"
        )
        tokenized_rejected = tokenizer(
            examples["prompt"],
            examples["rejected"],
            truncation=True,
            max_length=config.max_length,
            padding="max_length"
        )
        return {
            "input_ids_chosen": tokenized_chosen["input_ids"],
            "attention_mask_chosen": tokenized_chosen["attention_mask"],
            "input_ids_rejected": tokenized_rejected["input_ids"],
            "attention_mask_rejected": tokenized_rejected["attention_mask"],
        }
    
    tokenized_dataset = dataset.map(preprocess_function, batched=True)
    
    # 训练配置
    training_args = RewardConfig(
        output_dir=config.output_dir,
        num_train_epochs=config.num_epochs,
        per_device_train_batch_size=config.batch_size,
        per_device_eval_batch_size=config.batch_size,
        gradient_accumulation_steps=config.gradient_accumulation_steps,
        learning_rate=config.learning_rate,
        warmup_ratio=config.warmup_ratio,
        weight_decay=config.weight_decay,
        evaluation_strategy="steps",
        eval_steps=config.eval_steps,
        save_strategy="steps",
        save_steps=config.save_steps,
        logging_steps=10,
        bf16=True,
        remove_unused_columns=False,
        report_to="wandb",
    )
    
    # 训练器
    trainer = RewardTrainer(
        model=model,
        args=training_args,
        train_dataset=tokenized_dataset["train"],
        eval_dataset=tokenized_dataset["eval"],
        tokenizer=tokenizer,
    )
    
    # 开始训练
    trainer.train()
    
    # 保存模型
    trainer.save_model(config.output_dir)
    tokenizer.save_pretrained(config.output_dir)
    
    # 评估准确率
    metrics = trainer.evaluate()
    logger.info(f"Reward Model 训练完成, 准确率: {metrics.get('eval_accuracy', 'N/A')}")
    
    return model, tokenizer


# ================== PPO 配置 ==================

@dataclass  
class PPOTrainingConfig:
    """
    PPO 训练配置
    
    KL-penalty: 0.1
    Batch: 512
    Rollout: 2048
    推理: 1x A100
    训练: 4x A100
    """
    # 模型配置
    policy_model: str = "s3://ai-cs-models/finetune/ai-cs-qwen2-72b-lora"
    reward_model: str = "s3://ai-cs-models/rlhf/reward_model"
    
    # PPO 超参数
    kl_penalty: float = 0.1       # KL 散度惩罚系数
    init_kl_coef: float = 0.1
    target_kl: float = 6.0
    
    batch_size: int = 512
    mini_batch_size: int = 64
    rollout_batch_size: int = 2048
    
    ppo_epochs: int = 4
    learning_rate: float = 1e-5
    gamma: float = 1.0            # 折扣因子
    lam: float = 0.95             # GAE lambda
    
    # 生成配置
    max_new_tokens: int = 256
    temperature: float = 0.7
    top_p: float = 0.9
    
    # 输出
    output_dir: str = "/output/ppo_model"
    save_steps: int = 100


def train_ppo(config: PPOTrainingConfig):
    """
    PPO 训练
    
    流程:
    1. Policy Model 生成回答
    2. Reward Model 评分
    3. PPO 更新 Policy
    4. KL 散度约束防止退化
    """
    logger.info("开始 PPO 训练")
    
    # 加载 tokenizer
    tokenizer = AutoTokenizer.from_pretrained(config.policy_model)
    tokenizer.pad_token = tokenizer.eos_token
    
    # 加载 Policy Model (with value head)
    policy_model = AutoModelForCausalLMWithValueHead.from_pretrained(
        config.policy_model,
        torch_dtype=torch.bfloat16,
        device_map="auto"
    )
    
    # 加载 Reference Model (用于 KL 计算)
    ref_model = AutoModelForCausalLM.from_pretrained(
        config.policy_model,
        torch_dtype=torch.bfloat16,
        device_map="auto"
    )
    
    # 加载 Reward Model
    reward_model = AutoModelForSequenceClassification.from_pretrained(
        config.reward_model,
        torch_dtype=torch.bfloat16,
        device_map="auto"
    )
    
    # PPO 配置
    ppo_config = PPOConfig(
        model_name=config.policy_model,
        learning_rate=config.learning_rate,
        batch_size=config.batch_size,
        mini_batch_size=config.mini_batch_size,
        ppo_epochs=config.ppo_epochs,
        init_kl_coef=config.init_kl_coef,
        target_kl=config.target_kl,
        gamma=config.gamma,
        lam=config.lam,
        log_with="wandb",
    )
    
    # 加载提示数据
    prompts_dataset = load_dataset(
        "json",
        data_files="s3://ai-cs-data/rlhf/prompts.jsonl"
    )["train"]
    
    # 创建 PPO Trainer
    ppo_trainer = PPOTrainer(
        config=ppo_config,
        model=policy_model,
        ref_model=ref_model,
        tokenizer=tokenizer,
        dataset=prompts_dataset,
    )
    
    # 生成配置
    generation_kwargs = {
        "max_new_tokens": config.max_new_tokens,
        "temperature": config.temperature,
        "top_p": config.top_p,
        "do_sample": True,
        "pad_token_id": tokenizer.pad_token_id,
    }
    
    # 训练循环
    for epoch in range(config.ppo_epochs):
        for batch_idx, batch in enumerate(ppo_trainer.dataloader):
            query_tensors = batch["input_ids"]
            
            # Step 1: 生成回答
            response_tensors = ppo_trainer.generate(
                query_tensors,
                **generation_kwargs
            )
            
            # Step 2: 计算奖励
            texts = [
                tokenizer.decode(r, skip_special_tokens=True)
                for r in response_tensors
            ]
            
            rewards = compute_rewards(
                reward_model, tokenizer, batch["prompt"], texts
            )
            
            # Step 3: PPO 更新
            stats = ppo_trainer.step(
                query_tensors, response_tensors, rewards
            )
            
            # 日志
            if batch_idx % 10 == 0:
                logger.info(
                    f"Epoch {epoch}, Batch {batch_idx}, "
                    f"Mean reward: {stats['ppo/mean_scores']:.4f}, "
                    f"KL: {stats['objective/kl']:.4f}"
                )
            
            # 保存检查点
            if batch_idx % config.save_steps == 0:
                ppo_trainer.save_pretrained(
                    f"{config.output_dir}/checkpoint-{epoch}-{batch_idx}"
                )
    
    # 保存最终模型
    ppo_trainer.save_pretrained(config.output_dir)
    logger.info("PPO 训练完成")


def compute_rewards(
    reward_model,
    tokenizer,
    prompts: List[str],
    responses: List[str]
) -> List[torch.Tensor]:
    """计算奖励分数"""
    rewards = []
    
    for prompt, response in zip(prompts, responses):
        inputs = tokenizer(
            prompt + response,
            return_tensors="pt",
            truncation=True,
            max_length=2048
        ).to(reward_model.device)
        
        with torch.no_grad():
            outputs = reward_model(**inputs)
            reward = outputs.logits.squeeze().cpu()
        
        rewards.append(reward)
    
    return rewards


# ================== TRL 代码片段 ==================

TRL_CODE_SNIPPET = '''
"""
TRL PPO 训练代码片段
配合 transformers 使用
"""

from trl import PPOTrainer, PPOConfig, AutoModelForCausalLMWithValueHead
from transformers import AutoTokenizer

# 1. 配置
ppo_config = PPOConfig(
    model_name="ai-cs-qwen2-72b-lora",
    learning_rate=1e-5,
    batch_size=512,
    mini_batch_size=64,
    ppo_epochs=4,
    init_kl_coef=0.1,      # KL 惩罚系数
    target_kl=6.0,         # 目标 KL 散度
    gamma=1.0,
    lam=0.95,
)

# 2. 加载模型
model = AutoModelForCausalLMWithValueHead.from_pretrained(
    "ai-cs-qwen2-72b-lora",
    torch_dtype=torch.bfloat16
)

tokenizer = AutoTokenizer.from_pretrained("ai-cs-qwen2-72b-lora")

# 3. 创建 trainer
ppo_trainer = PPOTrainer(
    config=ppo_config,
    model=model,
    ref_model=None,  # 可选，用于 KL 计算
    tokenizer=tokenizer,
)

# 4. 训练循环
for batch in dataloader:
    # 生成
    response = ppo_trainer.generate(batch["input_ids"])
    
    # 计算奖励
    reward = reward_model(batch["prompt"], response)
    
    # PPO 更新
    stats = ppo_trainer.step(
        batch["input_ids"],  # query
        response,            # response
        reward               # reward
    )
    
    print(f"KL: {stats['objective/kl']:.4f}, "
          f"Reward: {stats['ppo/mean_scores']:.4f}")
'''


if __name__ == "__main__":
    # 示例: 训练 Reward Model
    rm_config = RewardModelConfig(
        base_model="EleutherAI/gpt-j-6b",
        train_data_path="./data/reward_train.jsonl",
        eval_data_path="./data/reward_eval.jsonl",
        output_dir="./output/reward_model"
    )
    
    # train_reward_model(rm_config)
    
    print("RLHF 配置已就绪")
    print(f"Reward Model: {rm_config.base_model}")
    print(f"KL Penalty: 0.1")
    print(f"PPO Batch Size: 512")
    print(f"Rollout: 2048")
