"""LangGraph 随访工作流的确定性测试（不依赖真实大模型）。"""
import asyncio
import os
import sys
import unittest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "site-packages311"))
sys.path.insert(0, ROOT)

from app.agents.followup_graph import FollowupWorkflow  # noqa: E402


def _run(coro):
    return asyncio.run(coro)


LOW_RISK_PATIENT = {
    "name": "张三",
    "age": 32,
    "gender": "男",
    "diagnosis": "急性胃肠炎",
    "instructions": "清淡饮食，口服补液",
}

HIGH_RISK_PATIENT = {
    "name": "李四",
    "age": 76,
    "gender": "男",
    "diagnosis": "急性心肌梗死",
    "instructions": "双联抗血小板，他汀调脂",
    "comorbidities": ["高血压", "糖尿病"],
}


class FollowupWorkflowTest(unittest.TestCase):

    def setUp(self):
        os.environ.pop("DEEPSEEK_API_KEY", None)
        self.workflow = FollowupWorkflow()

    def test_low_risk_creates_plan_and_tasks_without_escalation(self):
        result = _run(self.workflow.astart(LOW_RISK_PATIENT, "t-low"))

        self.assertEqual("low", result["risk"]["level"])
        self.assertFalse(result["escalation"]["required"])
        self.assertGreaterEqual(len(result["questionnaire"]), 3)
        self.assertTrue(result["plan"].get("revisit_date"))
        days = [t["due_days"] for t in result["tasks"]]
        self.assertEqual([7, 30], days)
        self.assertFalse(any(t["type"] == "HUMAN_REVIEW" for t in result["tasks"]))

    def test_high_risk_escalates_to_human(self):
        result = _run(self.workflow.astart(HIGH_RISK_PATIENT, "t-high"))

        self.assertEqual("high", result["risk"]["level"])
        self.assertTrue(result["escalation"]["required"])
        self.assertEqual("human", result["escalation"]["target"])
        self.assertEqual("HUMAN_REVIEW", result["tasks"][0]["type"])
        self.assertEqual(0, result["tasks"][0]["due_days"])

    def test_abnormal_feedback_escalates_on_same_thread(self):
        _run(self.workflow.astart(LOW_RISK_PATIENT, "t-feedback"))

        result = _run(self.workflow.afeedback("t-feedback", "今天胸痛伴呼吸困难"))

        self.assertTrue(result["abnormal"]["is_abnormal"])
        self.assertTrue(result["escalation"]["required"])
        self.assertEqual("high", result["risk"]["level"])
        self.assertEqual("HUMAN_REVIEW", result["tasks"][0]["type"])
        # checkpointer 保留了首次随访的患者上下文
        state = self.workflow.get_state("t-feedback")
        self.assertEqual("t-feedback", state["thread_id"])

    def test_normal_feedback_keeps_low_risk(self):
        _run(self.workflow.astart(LOW_RISK_PATIENT, "t-normal"))

        result = _run(self.workflow.afeedback("t-normal", "恢复良好，饮食正常"))

        self.assertFalse(result["abnormal"]["is_abnormal"])
        self.assertFalse(result["escalation"]["required"])
        self.assertEqual("low", result["risk"]["level"])

    def test_state_is_queryable_and_audited(self):
        _run(self.workflow.astart(HIGH_RISK_PATIENT, "t-state"))

        state = self.workflow.get_state("t-state")
        nodes = {entry["node"] for entry in state["audit"]}
        self.assertTrue({"route_mode", "assess_risk", "generate_plan",
                         "build_questionnaire", "escalate", "create_tasks", "finalize"} <= nodes)
        self.assertTrue(state["questionnaire"])
        self.assertTrue(state["tasks"])
        self.assertIn("summary", state["final"])

    def test_without_llm_key_uses_deterministic_template(self):
        result = _run(self.workflow.astart(LOW_RISK_PATIENT, "t-fallback"))

        self.assertGreaterEqual(len(result["questionnaire"]), 4)
        audit = [a for a in result["audit"] if a["node"] == "build_questionnaire"]
        self.assertTrue(audit)
        self.assertIn("llm=False", audit[0]["detail"])

    def test_threads_are_isolated(self):
        _run(self.workflow.astart(LOW_RISK_PATIENT, "t-a"))
        _run(self.workflow.astart(HIGH_RISK_PATIENT, "t-b"))

        self.assertEqual("low", self.workflow.get_state("t-a")["risk"]["level"])
        self.assertEqual("high", self.workflow.get_state("t-b")["risk"]["level"])


if __name__ == "__main__":
    unittest.main(verbosity=2)
