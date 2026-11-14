"""
随访管理 Agent
复用已有的随访/康复计划模块（规则引擎）。
"""
from typing import Dict, Any


class FollowupAgent:
    """随访管理 Agent"""

    def __init__(self):
        self.name = "随访管理Agent"
        self.description = "生成康复计划、管理随访任务、检测异常反馈"

    async def run(self, params: Dict[str, Any]) -> Dict[str, Any]:
        """
        执行随访管理
        params: {
            "action": "generate" | "check_abnormal" | "build_message",
            "diagnosis": "高血压",
            "instructions": "服用降压药",
            "feedback": "胸闷胸痛",  # 仅 check_abnormal 需要
            "days": 14  # 仅 build_message 需要
        }
        """
        action = params.get("action", "generate")

        try:
            if action == "generate":
                from app.rehab_plan import generate_rehab_plan as _gen
                result = _gen(
                    discharge_diagnosis=params.get("diagnosis", ""),
                    discharge_instructions=params.get("instructions", ""),
                )
                return {
                    "success": True,
                    "agent": self.name,
                    "action": "生成康复计划",
                    "result": result,
                    "summary": self._format_rehab(result)
                }
            elif action == "check_abnormal":
                from app.rehab_plan import detect_abnormal_response
                result = detect_abnormal_response(params.get("feedback", ""))
                return {
                    "success": True,
                    "agent": self.name,
                    "action": "异常检测",
                    "result": result,
                    "summary": self._format_abnormal(result)
                }
            elif action == "build_message":
                from app.rehab_plan import build_followup_message
                result = build_followup_message(
                    params.get("days", 7),
                    params.get("revisit_dept", ""),
                    params.get("revisit_date", ""),
                )
                return {
                    "success": True,
                    "agent": self.name,
                    "action": "构建消息",
                    "result": result,
                    "summary": result.get("message", "")
                }
            else:
                return {"error": f"未知操作: {action}", "success": False}
        except Exception as e:
            return {"error": str(e), "success": False}

    def _format_rehab(self, data: Dict) -> str:
        text = "【康复计划】\n"
        text += f"用药：{data.get('medication_plan', '待补充')}\n"
        text += f"复诊：{data.get('revisit_date', '待补充')}（{data.get('revisit_dept', '')}）\n"
        text += f"饮食：{data.get('diet_advice', '待补充')}\n"
        text += f"运动：{data.get('exercise_advice', '待补充')}\n"
        text += f"注意事项：{data.get('precautions', '待补充')}"
        return text

    def _format_abnormal(self, data: Dict) -> str:
        if data.get("is_abnormal"):
            return f"⚠️ 检测到异常！关键词：{', '.join(data.get('matched_keywords', []))}"
        return "✅ 无异常"
