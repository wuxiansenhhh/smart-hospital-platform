"""
LangGraph 智能随访工作流。

与既有 FollowupAgent（规则引擎）的区别：
  - FollowupAgent 只做单次函数调用；
  - 本模块用 StateGraph 编排「风险分层 → 康复计划 → 随访问卷 → 异常升级 → 任务生成」，
    并用 checkpointer 按 thread_id 保存状态，支持患者反馈后在同一会话上继续运行。

LLM 策略：配置 DEEPSEEK_API_KEY 时用大模型生成随访问卷，否则回退到确定性模板。
两条路径输出结构一致，便于测试与降级。
"""
import json
import operator
import os
import re
from datetime import datetime, timezone
from typing import Annotated, Any, Dict, List, TypedDict

from langgraph.checkpoint.memory import InMemorySaver
from langgraph.graph import END, START, StateGraph

from app.rehab_plan import build_followup_message, detect_abnormal_response, generate_rehab_plan


# ---------- 风险规则 ----------

HIGH_RISK_KEYWORDS = [
    "心梗", "心肌梗死", "心力衰竭", "心衰", "脑卒中", "卒中", "脑出血",
    "呼吸衰竭", "慢性阻塞性肺疾病", "COPD", "肺栓塞", "恶性肿瘤", "癌症",
    "肾功能不全", "透析", "术后", "手术",
]
MEDIUM_RISK_KEYWORDS = [
    "高血压", "糖尿病", "冠心病", "房颤", "哮喘", "肺炎", "肝硬化", "贫血",
]

RED_FLAG_SYMPTOMS = ["胸痛", "胸闷", "呼吸困难", "意识模糊", "高热", "咯血", "晕厥", "持续呕吐"]


class FollowupState(TypedDict, total=False):
    thread_id: str
    patient: Dict[str, Any]
    feedback: str
    risk: Dict[str, Any]
    plan: Dict[str, Any]
    questionnaire: List[str]
    abnormal: Dict[str, Any]
    escalation: Dict[str, Any]
    tasks: List[Dict[str, Any]]
    final: Dict[str, Any]
    audit: Annotated[List[Dict[str, Any]], operator.add]


def _now() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def _audit(node: str, detail: str, **extra: Any) -> Dict[str, Any]:
    entry = {"node": node, "at": _now(), "detail": detail}
    entry.update(extra)
    return entry


class FollowupWorkflow:
    """LangGraph 多智能体随访工作流。"""

    def __init__(self, checkpointer: Any = None):
        self.checkpointer = checkpointer or InMemorySaver()
        self.app = self._build().compile(checkpointer=self.checkpointer)

    # ---------- 图构建 ----------

    def _build(self) -> StateGraph:
        graph = StateGraph(FollowupState)

        graph.add_node("route_mode", self._route_mode)
        graph.add_node("assess_risk", self._assess_risk)
        graph.add_node("generate_plan", self._generate_plan)
        graph.add_node("build_questionnaire", self._build_questionnaire)
        graph.add_node("check_feedback", self._check_feedback)
        graph.add_node("escalate", self._escalate)
        graph.add_node("create_tasks", self._create_tasks)
        graph.add_node("finalize", self._finalize)

        graph.add_edge(START, "route_mode")
        graph.add_conditional_edges("route_mode", self._mode_router, {
            "start": "assess_risk",
            "feedback": "check_feedback",
        })
        graph.add_edge("assess_risk", "generate_plan")
        graph.add_edge("generate_plan", "build_questionnaire")
        graph.add_conditional_edges("build_questionnaire", self._risk_router, {
            "escalate": "escalate",
            "normal": "create_tasks",
        })
        graph.add_conditional_edges("check_feedback", self._feedback_router, {
            "escalate": "escalate",
            "normal": "create_tasks",
        })
        graph.add_edge("escalate", "create_tasks")
        graph.add_edge("create_tasks", "finalize")
        graph.add_edge("finalize", END)
        return graph

    # ---------- 入口路由 ----------

    def _route_mode(self, state: FollowupState) -> Dict[str, Any]:
        mode = "feedback" if (state.get("feedback") or "").strip() else "start"
        return {
            "audit": [_audit("route_mode", f"mode={mode}, thread={state.get('thread_id', '')}")],
        }

    def _mode_router(self, state: FollowupState) -> str:
        return "feedback" if (state.get("feedback") or "").strip() else "start"

    # ---------- 节点 ----------

    def _assess_risk(self, state: FollowupState) -> Dict[str, Any]:
        patient = state.get("patient") or {}
        diagnosis = str(patient.get("diagnosis", ""))
        score = 0
        reasons: List[str] = []

        if any(k in diagnosis for k in HIGH_RISK_KEYWORDS):
            score += 3
            reasons.append("诊断包含高风险病种")
        elif any(k in diagnosis for k in MEDIUM_RISK_KEYWORDS):
            score += 1
            reasons.append("诊断包含中风险慢病")

        age = _parse_age(patient.get("age"))
        if age is not None and age >= 70:
            score += 2
            reasons.append("年龄≥70")
        elif age is not None and age >= 60:
            score += 1
            reasons.append("年龄≥60")

        comorbidities = patient.get("comorbidities") or []
        if isinstance(comorbidities, list) and comorbidities:
            score += min(len(comorbidities), 2)
            reasons.append(f"合并症{len(comorbidities)}项")

        if state.get("abnormal", {}).get("is_abnormal"):
            score += 3
            reasons.append("患者反馈异常症状")

        level = "high" if score >= 3 else ("medium" if score >= 1 else "low")
        return {
            "risk": {"level": level, "score": score, "reasons": reasons or ["无高危因素"]},
            "audit": [_audit("assess_risk", f"level={level}, score={score}")],
        }

    def _generate_plan(self, state: FollowupState) -> Dict[str, Any]:
        patient = state.get("patient") or {}
        plan = generate_rehab_plan(
            patient_name=str(patient.get("name", "")),
            age=str(patient.get("age", "")),
            gender=str(patient.get("gender", "")),
            discharge_diagnosis=str(patient.get("diagnosis", "")),
            discharge_instructions=str(patient.get("instructions", "")),
            surgery_info=str(patient.get("surgery", "")),
        )
        return {
            "plan": plan,
            "audit": [_audit("generate_plan", f"revisit={plan.get('revisit_date', '')}")],
        }

    def _build_questionnaire(self, state: FollowupState) -> Dict[str, Any]:
        patient = state.get("patient") or {}
        risk = state.get("risk") or {}
        questions, llm_used = _generate_questionnaire(patient, risk)
        return {
            "questionnaire": questions,
            "audit": [_audit("build_questionnaire", f"{len(questions)} questions, llm={llm_used}")],
        }

    def _check_feedback(self, state: FollowupState) -> Dict[str, Any]:
        feedback = state.get("feedback") or ""
        abnormal = detect_abnormal_response(feedback)
        # 反馈异常时同步抬高风险分，保证任务与升级口径一致
        risk = dict(state.get("risk") or {"level": "low", "score": 0, "reasons": []})
        if abnormal.get("is_abnormal"):
            risk["score"] = int(risk.get("score", 0)) + 3
            risk["level"] = "high"
            risk["reasons"] = list(risk.get("reasons") or []) + ["患者反馈异常症状"]
        return {
            "abnormal": abnormal,
            "risk": risk,
            "audit": [_audit("check_feedback", f"abnormal={abnormal.get('is_abnormal')}",
                             keywords=abnormal.get("matched_keywords", []))],
        }

    def _escalate(self, state: FollowupState) -> Dict[str, Any]:
        risk = state.get("risk") or {}
        if state.get("abnormal", {}).get("is_abnormal"):
            reason = "随访反馈命中异常关键词：" + "、".join(state["abnormal"].get("matched_keywords", []))
        else:
            reason = "风险分层为 high：" + "；".join(risk.get("reasons", []))
        return {
            "escalation": {
                "required": True,
                "target": "human",
                "sla_hours": 2,
                "reason": reason,
            },
            "audit": [_audit("escalate", reason)],
        }

    def _create_tasks(self, state: FollowupState) -> Dict[str, Any]:
        risk = state.get("risk") or {}
        plan = state.get("plan") or {}
        escalation = state.get("escalation") or {"required": False}

        level = risk.get("level", "low")
        timeline = {"high": [1, 3, 7, 14, 30], "medium": [3, 7, 14, 30], "low": [7, 30]}[level]
        tasks: List[Dict[str, Any]] = []

        if escalation.get("required"):
            tasks.append({
                "type": "HUMAN_REVIEW",
                "due_days": 0,
                "channel": "worklist",
                "status": "PENDING",
                "message": "请医生在 2 小时内复核该随访异常：" + escalation.get("reason", ""),
            })

        for day in timeline:
            message = build_followup_message(day, plan.get("revisit_dept", ""), plan.get("revisit_date", ""))
            tasks.append({
                "type": message["task_type"],
                "due_days": day,
                "channel": "app",
                "status": "PENDING",
                "message": message["message"],
            })

        return {
            "tasks": tasks,
            "audit": [_audit("create_tasks", f"{len(tasks)} tasks, level={level}")],
        }

    def _finalize(self, state: FollowupState) -> Dict[str, Any]:
        risk = state.get("risk") or {}
        escalation = state.get("escalation") or {"required": False}
        final = {
            "thread_id": state.get("thread_id", ""),
            "risk_level": risk.get("level", "low"),
            "risk_score": risk.get("score", 0),
            "escalated": bool(escalation.get("required")),
            "task_count": len(state.get("tasks") or []),
            "questionnaire": state.get("questionnaire") or [],
            "summary": _summary(risk, escalation, len(state.get("tasks") or [])),
        }
        return {
            "final": final,
            "audit": [_audit("finalize", final["summary"])],
        }

    def _risk_router(self, state: FollowupState) -> str:
        level = (state.get("risk") or {}).get("level", "low")
        return "escalate" if level == "high" else "normal"

    def _feedback_router(self, state: FollowupState) -> str:
        if (state.get("abnormal") or {}).get("is_abnormal"):
            return "escalate"
        level = (state.get("risk") or {}).get("level", "low")
        return "escalate" if level == "high" else "normal"

    # ---------- 对外接口 ----------

    async def astart(self, patient: Dict[str, Any], thread_id: str) -> Dict[str, Any]:
        state = {
            "thread_id": thread_id,
            "patient": patient,
            "feedback": "",
            "audit": [],
        }
        return await self._run(state, thread_id)

    async def afeedback(self, thread_id: str, feedback: str) -> Dict[str, Any]:
        return await self._run({"feedback": feedback}, thread_id)

    async def _run(self, payload: Dict[str, Any], thread_id: str) -> Dict[str, Any]:
        config = {"configurable": {"thread_id": thread_id}}
        result = await self.app.ainvoke(payload, config=config)
        return _public_view(result)

    def get_state(self, thread_id: str) -> Dict[str, Any]:
        config = {"configurable": {"thread_id": thread_id}}
        snapshot = self.app.get_state(config)
        return _public_view(snapshot.values if snapshot else {})


# ---------- 工具函数 ----------

def _parse_age(value: Any) -> Any:
    if isinstance(value, int):
        return value
    match = re.search(r"\d+", str(value or ""))
    return int(match.group()) if match else None


def _generate_questionnaire(patient: Dict[str, Any], risk: Dict[str, Any]) -> Any:
    """优先调用 DeepSeek 生成问卷；无密钥或调用失败时回退模板。"""
    fallback = _fallback_questionnaire(patient, risk)
    api_key = os.environ.get("DEEPSEEK_API_KEY")
    if not api_key:
        return fallback, False

    try:
        import requests

        prompt = (
            "你是随访护士。根据以下信息生成 5 条随访问卷问题，只输出 JSON 字符串数组，不要解释。\n"
            f"出院诊断：{patient.get('diagnosis', '')}\n"
            f"年龄：{patient.get('age', '')}\n"
            f"风险等级：{risk.get('level', 'low')}\n"
            f"必须包含需要立即就医的警示症状：{', '.join(RED_FLAG_SYMPTOMS)}"
        )
        response = requests.post(
            "https://api.deepseek.com/chat/completions",
            headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
            json={
                "model": "deepseek-chat",
                "messages": [{"role": "user", "content": prompt}],
                "temperature": 0.2,
            },
            timeout=8,
        )
        response.raise_for_status()
        content = response.json()["choices"][0]["message"]["content"]
        match = re.search(r"\[.*\]", content, re.S)
        questions = json.loads(match.group()) if match else []
        questions = [str(q).strip() for q in questions if str(q).strip()]
        if len(questions) >= 3:
            return questions[:6], True
    except Exception:
        pass
    return fallback, False


def _fallback_questionnaire(patient: Dict[str, Any], risk: Dict[str, Any]) -> List[str]:
    diagnosis = str(patient.get("diagnosis", "")) or "本次出院疾病"
    questions = [
        f"出院后{diagnosis}相关症状是否缓解？请描述当前变化。",
        "是否按时按量服药？有无漏服或不良反应？",
        "饮食、睡眠和日常活动恢复情况如何？",
        "是否出现胸痛、胸闷、呼吸困难、意识模糊、高热、咯血、晕厥或持续呕吐？",
    ]
    if risk.get("level") == "high":
        questions.append("今日是否测量血压/血糖/体温等指标？请填写具体数值。")
        questions.append("是否需要医生尽快联系您？请说明最困扰的症状。")
    else:
        questions.append("对复诊时间或康复计划是否有疑问？")
    return questions


def _summary(risk: Dict[str, Any], escalation: Dict[str, Any], task_count: int) -> str:
    text = f"风险等级：{risk.get('level', 'low')}（{risk.get('score', 0)} 分），已生成 {task_count} 个随访任务。"
    if escalation.get("required"):
        text += f" 已升级人工：{escalation.get('reason', '')}"
    else:
        text += " 按计划自动随访。"
    return text


def _public_view(state: Dict[str, Any]) -> Dict[str, Any]:
    return {
        "thread_id": state.get("thread_id", ""),
        "risk": state.get("risk") or {},
        "plan": state.get("plan") or {},
        "questionnaire": state.get("questionnaire") or [],
        "abnormal": state.get("abnormal") or {},
        "escalation": state.get("escalation") or {"required": False},
        "tasks": state.get("tasks") or [],
        "final": state.get("final") or {},
        "audit": state.get("audit") or [],
    }
