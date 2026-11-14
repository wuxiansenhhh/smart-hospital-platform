"""
Supervisor 多智能体总控
基于 LangGraph 构建意图识别与任务分发。
"""
from typing import Dict, Any, List, TypedDict
import re
from enum import Enum

from langgraph.graph import StateGraph, END

from .ecg_agent import ECGDianosisAgent
from .medical_record_agent import MedicalRecordAgent
from .followup_agent import FollowupAgent


class Intent(str, Enum):
    ECG = "ecg"
    MEDICAL_RECORD = "medical_record"
    FOLLOWUP = "followup"
    KNOWLEDGE = "knowledge"
    CHAT = "chat"
    UNKNOWN = "unknown"


# 意图关键词映射（顺序即优先级：强意图词优先，避免"胸闷"误抢"随访反馈"场景）
INTENT_KEYWORDS = [
    (Intent.FOLLOWUP, ["随访", "康复", "出院", "复查", "术后", "恢复", "复诊"]),
    (Intent.MEDICAL_RECORD, ["写病历", "生成病历", "病历草稿", "主诉", "现病史", "病历"]),
    (Intent.ECG, ["胸痛", "胸闷", "心慌", "心电图", "ECG", "心电", "ST段", "心悸"]),
    (Intent.KNOWLEDGE, ["是什么", "怎么办", "指南", "诊断标准"]),
]


class AgentState(TypedDict, total=False):
    """LangGraph 状态"""
    input: str
    intent: str
    params: Dict[str, Any]
    agent_result: Dict[str, Any]
    final_output: str
    messages: List[Dict[str, str]]


class ClinicalSupervisor:
    """临床辅助决策 Supervisor"""

    def __init__(self):
        self.ecg_agent = ECGDianosisAgent()
        self.medical_record_agent = MedicalRecordAgent()
        self.followup_agent = FollowupAgent()
        self.graph = self._build_graph()
        self.app = self.graph.compile()

    def _build_graph(self) -> StateGraph:
        """构建 LangGraph 工作流"""
        graph = StateGraph(AgentState)

        graph.add_node("intent_recognition", self._intent_recognition)
        graph.add_node("ecg_agent", self._run_ecg_agent)
        graph.add_node("medical_record_agent", self._run_medical_record_agent)
        graph.add_node("followup_agent", self._run_followup_agent)
        graph.add_node("chat_agent", self._run_chat_agent)
        graph.add_node("finalize", self._finalize)

        graph.set_entry_point("intent_recognition")

        graph.add_conditional_edges(
            "intent_recognition",
            self._route_by_intent,
            {
                "ecg": "ecg_agent",
                "medical_record": "medical_record_agent",
                "followup": "followup_agent",
                "chat": "chat_agent",
                "unknown": "chat_agent",
            }
        )

        graph.add_edge("ecg_agent", "finalize")
        graph.add_edge("medical_record_agent", "finalize")
        graph.add_edge("followup_agent", "finalize")
        graph.add_edge("chat_agent", "finalize")
        graph.add_edge("finalize", END)

        return graph

    def _intent_recognition(self, state: AgentState) -> AgentState:
        """意图识别"""
        user_input = state.get("input", "")
        params: Dict[str, Any] = {}

        # 病历生成：提取主诉、现病史、查体
        chief_match = re.search(r'主诉[：:]\s*([^\n]+)', user_input)
        if chief_match:
            params["chief_complaint"] = chief_match.group(1).strip()
        present_match = re.search(r'现病史[：:]\s*([^\n]+)', user_input)
        if present_match:
            params["present_illness"] = present_match.group(1).strip()
        exam_match = re.search(r'查体[：:]\s*([^\n]+)', user_input)
        if exam_match:
            params["physical_exam"] = exam_match.group(1).strip()

        # 随访管理：提取诊断和医嘱
        diag_match = re.search(r'诊断[：:]\s*([^\n]+)', user_input)
        if diag_match:
            params["diagnosis"] = diag_match.group(1).strip()
        inst_match = re.search(r'医嘱[：:]\s*([^\n]+)', user_input)
        if inst_match:
            params["instructions"] = inst_match.group(1).strip()

        # ECG：提取文件路径（.npy 结尾）
        path_match = re.search(r'([A-Za-z]:\\[^\s]+\.npy)', user_input)
        if path_match:
            params["file_path"] = path_match.group(1).strip()
        elif "心电图" in user_input or "ECG" in user_input or "心电" in user_input:
            params["file_path"] = (
                "D:/paper/paper1/dataset/ptb-xl-a-large-publicly-available-electrocardiography-dataset-1.0.3/signals_npy/1.npy"
            )

        # 意图匹配
        intent = Intent.UNKNOWN
        for intent_type, keywords in INTENT_KEYWORDS:
            if any(kw in user_input for kw in keywords):
                intent = intent_type
                break

        # 如果包含"写"或"生成"且没有其他明确意图，默认为病历生成
        if intent == Intent.UNKNOWN and ("写" in user_input or "生成" in user_input):
            intent = Intent.MEDICAL_RECORD

        state["intent"] = intent.value
        state["params"] = params
        state["messages"] = [
            {"role": "user", "content": user_input},
            {"role": "system", "content": f"识别意图: {intent.value}"}
        ]
        return state

    def _route_by_intent(self, state: AgentState) -> str:
        """路由到对应的 Agent"""
        intent = state.get("intent", "unknown")
        if intent == Intent.ECG.value:
            return "ecg"
        elif intent == Intent.MEDICAL_RECORD.value:
            return "medical_record"
        elif intent == Intent.FOLLOWUP.value:
            return "followup"
        else:
            return "chat"

    async def _run_ecg_agent(self, state: AgentState) -> AgentState:
        result = await self.ecg_agent.run(state.get("params", {}))
        state["agent_result"] = result
        return state

    async def _run_medical_record_agent(self, state: AgentState) -> AgentState:
        result = await self.medical_record_agent.run(state.get("params", {}))
        state["agent_result"] = result
        return state

    async def _run_followup_agent(self, state: AgentState) -> AgentState:
        params = state.get("params", {})
        if "action" not in params:
            user_input = state.get("input", "")
            if "异常" in user_input or "反馈" in user_input:
                params["action"] = "check_abnormal"
                params["feedback"] = user_input
            else:
                params["action"] = "generate"
        result = await self.followup_agent.run(params)
        state["agent_result"] = result
        return state

    async def _run_chat_agent(self, state: AgentState) -> AgentState:
        user_input = state.get("input", "")
        state["agent_result"] = {
            "success": True,
            "agent": "ChatAgent",
            "summary": (
                f"收到您的输入：{user_input}。\n\n"
                "当前支持的智能体功能：\n"
                "1. ECG诊断：输入'胸痛'、'胸闷'、'心电图'触发\n"
                "2. 病历生成：输入'写病历'、'生成病历'、'主诉'触发\n"
                "3. 随访管理：输入'随访'、'康复'、'出院'触发\n\n"
                "如需帮助，请明确您要使用的功能。"
            ),
        }
        return state

    async def _finalize(self, state: AgentState) -> AgentState:
        result = state.get("agent_result", {})
        if result.get("success"):
            state["final_output"] = result.get("summary", "处理完成")
        else:
            state["final_output"] = f"处理失败：{result.get('error', '未知错误')}"

        msgs = list(state.get("messages", []))
        msgs.append({"role": "assistant", "content": state["final_output"]})
        state["messages"] = msgs
        return state

    async def process(self, user_input: str, thread_id: str = "default") -> Dict[str, Any]:
        """处理用户输入"""
        initial_state: AgentState = {
            "input": user_input,
            "intent": "",
            "params": {},
            "agent_result": {},
            "final_output": "",
            "messages": []
        }

        try:
            final_state = await self.app.ainvoke(initial_state)
            return {
                "success": True,
                "intent": final_state.get("intent", "unknown"),
                "output": final_state.get("final_output", ""),
                "messages": final_state.get("messages", [])
            }
        except Exception as e:
            return {
                "success": False,
                "error": str(e),
                "output": f"处理失败：{e}"
            }


# 全局实例
supervisor = ClinicalSupervisor()
