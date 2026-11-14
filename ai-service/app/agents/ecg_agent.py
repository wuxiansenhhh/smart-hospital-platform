"""
ECG 诊断 Agent
调用已有的 ECG 模型服务（通过后端 /api/ai/ecg 转发到 ai-service /api/models/ecg/predict）。
"""
import httpx
from typing import Dict, Any


# 后端 Spring Boot 代理端点（内部会转发到 ai-service 的 ECG 双分支模型推理）
ECG_SERVICE_URL = "http://localhost:8080/api/ai/ecg"


class ECGDianosisAgent:
    """ECG 诊断 Agent"""

    def __init__(self):
        self.name = "ECG诊断Agent"
        self.description = "分析心电图信号，输出5类诊断概率分布（NORM/MI/STTC/CD/HYP）"

    async def run(self, params: Dict[str, Any]) -> Dict[str, Any]:
        """
        执行 ECG 诊断
        params: {"file_path": "path/to/ecg.npy"}
        """
        file_path = params.get("file_path")
        if not file_path:
            return {"error": "缺少 file_path 参数", "success": False}

        try:
            async with httpx.AsyncClient(timeout=30.0) as client:
                response = await client.post(
                    ECG_SERVICE_URL,
                    json={"filePath": file_path}
                )
                if response.status_code == 200:
                    data = response.json()
                    return {
                        "success": True,
                        "agent": self.name,
                        "result": data.get("prediction", {}),
                        "summary": self._format_result(data)
                    }
                else:
                    return {"error": f"ECG 服务异常: {response.status_code}", "success": False}
        except Exception as e:
            return {"error": str(e), "success": False}

    def _format_result(self, data: Dict) -> str:
        """格式化结果为可读文本"""
        pred = data.get("prediction", {})
        class_names = pred.get("class_names", [])
        probs = pred.get("probabilities", [])
        predicted = pred.get("predicted_class", "未知")

        text = f"【ECG 诊断结果】\n预测诊断：{predicted}\n"
        if class_names and probs:
            text += "概率分布：\n"
            for name, prob in zip(class_names, probs):
                text += f"  {name}: {prob*100:.2f}%\n"
        text += "\n⚠️ AI建议仅供参考，需医生确认"
        return text
