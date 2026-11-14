"""
病历生成 Agent
复用已有的病历生成模块（规则引擎 / DeepSeek LLM 双模式）。
"""
from typing import Dict, Any


class MedicalRecordAgent:
    """病历生成 Agent"""

    def __init__(self):
        self.name = "病历生成Agent"
        self.description = "根据主诉、现病史、查体生成结构化病历草稿"

    async def run(self, params: Dict[str, Any]) -> Dict[str, Any]:
        """
        执行病历生成
        params: {
            "chief_complaint": "发热咳嗽3天",
            "present_illness": "3天前...",
            "physical_exam": "咽部充血..."
        }
        """
        chief_complaint = params.get("chief_complaint", "")
        present_illness = params.get("present_illness", "")
        physical_exam = params.get("physical_exam", "")

        if not chief_complaint:
            return {"error": "缺少主诉信息", "success": False}

        try:
            from app.medical_record import generate_medical_record as _gen

            result = _gen(
                chief_complaint=chief_complaint,
                present_illness=present_illness,
                physical_exam=physical_exam,
            )

            return {
                "success": True,
                "agent": self.name,
                "result": result,
                "summary": self._format_result(result)
            }
        except Exception as e:
            return {"error": str(e), "success": False}

    def _format_result(self, data: Dict) -> str:
        """格式化结果为可读文本"""
        if not data:
            return "【病历生成】暂无结果"

        diagnosis = data.get("diagnosis", "待补充")
        treatment = data.get("treatment_plan", "待补充")
        exams = data.get("exam_suggestions", "待补充")
        advice = data.get("health_advice", "待补充")

        text = "【AI 生成病历草稿】\n\n"
        text += f"初步诊断：{diagnosis}\n"
        text += f"治疗建议：{treatment}\n"
        text += f"检查建议：{exams}\n"
        text += f"健康建议：{advice}\n\n"
        text += "⚠️ AI建议仅供参考，需医生确认"
        return text
