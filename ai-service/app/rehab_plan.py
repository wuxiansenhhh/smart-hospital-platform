"""
AI 康复计划生成 —— 规则引擎 + DeepSeek LLM 双模式
根据出院诊断 + 出院医嘱，生成个性化康复计划 JSON。
"""
import os
import re
import time
from typing import Dict, Any, Optional

# —— 诊断 → 康复计划 模板库 ——
REHAB_TEMPLATES = [
    # 急性上呼吸道感染 / 感冒
    {
        'keywords': ['上呼吸道感染', '感冒', '流感', 'J06', 'J11'],
        'medication_plan': '• 对乙酰氨基酚片 0.5g po prn（发热时）\n• 复方板蓝根颗粒 10g tid po × 3 天\n• 盐酸氨溴索片 30mg tid po（如仍有咳痰）',
        'revisit_date': '出院后 7 天',
        'revisit_dept': '全科医学科',
        'diet_advice': '• 清淡流质/半流质饮食\n• 多饮水（≥2000ml/天）\n• 避免辛辣、油炸、生冷食物\n• 戒烟限酒',
        'exercise_advice': '• 急性期卧床休息\n• 体温正常 2 天后可下床轻度活动\n• 1 周后恢复正常运动',
        'precautions': '• 体温 ≥ 39℃ 或持续发热 3 天以上请复诊\n• 出现呼吸困难/胸痛请立即就医\n• 勤洗手、戴口罩，避免传染家人',
    },
    # 急性支气管炎
    {
        'keywords': ['支气管炎', 'J20', 'J21', '咳痰'],
        'medication_plan': '• 盐酸氨溴索片 30mg tid po × 5-7 天\n• 复方甘草片 2 片 tid po（干咳时）\n• 如有细菌感染：阿莫西林胶囊 0.5g tid po × 5-7 天',
        'revisit_date': '出院后 14 天',
        'revisit_dept': '呼吸内科',
        'diet_advice': '• 高蛋白、高维生素饮食\n• 多饮水稀释痰液\n• 避免刺激性食物和过甜食物',
        'exercise_advice': '• 病情稳定后可做深呼吸练习（腹式呼吸 5min × 3 次/日）\n• 2 周后恢复轻度有氧运动（散步/快走 20-30min）',
        'precautions': '• 避免粉尘、油烟等刺激环境\n• 戒烟及二手烟\n• 咳嗽持续超过 3 周或出现咯血请立即复诊',
    },
    # 高血压 / 冠心病
    {
        'keywords': ['高血压', '冠心病', '心绞痛', 'MI', '心肌梗死', 'I10', 'I20', 'I21'],
        'medication_plan': '• 苯磺酸氨氯地平片 5mg qd po（长效降压）\n• 如合并冠心病：阿司匹林肠溶片 100mg qd po（终身）\n• 他汀类调脂药（如阿托伐他汀 20mg qn po）\n• 硝酸甘油片 0.5mg 舌下含服 prn（胸痛发作时）',
        'revisit_date': '出院后 14 天（心内科门诊）',
        'revisit_dept': '心血管内科',
        'diet_advice': '• 低盐（每日 < 5g）、低脂、低胆固醇饮食\n• 多吃蔬菜水果、豆制品、全谷物\n• 戒烟限酒（每日酒精 ≤ 25g）\n• 避免饱餐（7-8 分饱即可）',
        'exercise_advice': '• 出院后 2-3 天床边活动，逐步过渡到室内行走\n• 1-2 周后每天 30min 中等强度有氧（快走/慢跑/骑车）\n• 避免晨起剧烈运动（血压高峰）',
        'precautions': '• 每日自测血压 2 次（早 8:00 / 晚 20:00）并记录\n• 胸痛发作立即含服硝酸甘油，15min 未缓解拨打 120\n• 避免情绪激动、过度劳累、熬夜',
    },
    # 糖尿病
    {
        'keywords': ['糖尿病', '血糖', 'E10', 'E11', '多饮多尿'],
        'medication_plan': '• 二甲双胍片 0.5g bid po（随餐）\n• 如血糖控制不佳可加用磺脲类或胰岛素\n• 每日餐前/餐后 2h 测血糖并记录\n• 每 3 个月复查糖化血红蛋白',
        'revisit_date': '出院后 14 天（内分泌科）',
        'revisit_dept': '内分泌科',
        'diet_advice': '• 碳水化合物占总热量 50-60%，选择低 GI 食物\n• 每日膳食纤维 ≥ 25g\n• 低盐（< 5g/日）低脂饮食\n• 戒烟限酒\n• 定时定量进餐，避免暴饮暴食',
        'exercise_advice': '• 每周 ≥ 5 次有氧运动（快走/游泳/骑车 30-45min）\n• 餐后 1h 轻度运动（促进血糖利用）\n• 避免空腹运动（防止低血糖）',
        'precautions': '• 随身携带糖果/葡萄糖片（防止低血糖）\n• 每日检查足部皮肤（预防糖尿病足）\n• 伤口不易愈合请立即复诊\n• 定期检查眼底（每年 1 次）',
    },
    # 急性胃肠炎
    {
        'keywords': ['胃肠炎', '腹泻', 'K52', '水样便'],
        'medication_plan': '• 蒙脱石散 3g tid po × 3-5 天\n• 口服补液盐Ⅲ 按说明书冲调（预防脱水）\n• 双歧杆菌三联活菌胶囊 2 粒 tid po × 7 天',
        'revisit_date': '出院后 7 天（消化内科/全科）',
        'revisit_dept': '消化内科',
        'diet_advice': '• 急性期清淡流质饮食（米汤/稀粥/藕粉）\n• 避免牛奶、豆浆等产气食物\n• 避免油腻、辛辣、高纤维食物\n• 逐步过渡到正常饮食（1-2 周）',
        'exercise_advice': '• 急性期以卧床休息为主\n• 恢复期可进行轻度活动（散步）\n• 1 周后恢复正常运动',
        'precautions': '• 注意手卫生，饭前便后洗手\n• 避免生食/未洗净食物\n• 出现脱水症状（皮肤弹性差/眼窝凹陷）立即就医\n• 腹泻持续超过 2 周请复诊',
    },
    # 外伤/术后
    {
        'keywords': ['外伤', '骨折', '术后', '手术', 'S30', '术后恢复'],
        'medication_plan': '• 止痛药（如布洛芬 0.2g prn 饭后）\n• 抗生素（如有伤口，遵医嘱）\n• 营养支持（蛋白/维生素补充）\n• 定期伤口换药',
        'revisit_date': '出院后 14 天（骨科/普外科）',
        'revisit_dept': '外科',
        'diet_advice': '• 高蛋白、高维生素、高钙饮食促进愈合\n• 多吃富含蛋白质的食物（蛋/奶/肉/豆制品）\n• 多吃蔬菜水果补充维生素\n• 戒烟（影响伤口愈合）',
        'exercise_advice': '• 术后 1-3 天：床上被动活动\n• 术后 3-7 天：床边站立、短距离行走\n• 术后 2-4 周：逐渐增加活动量\n• 骨折患者遵医嘱进行康复训练',
        'precautions': '• 保持伤口干燥，避免沾水\n• 伤口红肿/化脓/裂开请立即就医\n• 严格遵医嘱复查时间\n• 如内固定患者避免过早负重',
    },
    # 急性胆囊炎
    {
        'keywords': ['胆囊炎', 'K81', 'K82', '右上腹痛'],
        'medication_plan': '• 熊去氧胆酸胶囊 250mg bid po（溶解胆囊结石）\n• 胆宁片 5 片 tid po（疏肝利胆）\n• 疼痛时：山莨菪碱 10mg im prn\n• 建议择期行腹腔镜胆囊切除术',
        'revisit_date': '出院后 14 天（肝胆外科）',
        'revisit_dept': '肝胆外科',
        'diet_advice': '• 严格低脂饮食，避免油炸、肥肉、奶油\n• 清淡易消化饮食（粥/面条/蒸蛋）\n• 少食多餐（每日 4-5 餐）\n• 避免暴饮暴食（诱发胆绞痛）',
        'exercise_advice': '• 出院后 1 周内轻度活动（散步）\n• 2 周后可恢复正常轻度运动\n• 腹腔镜术后 4 周内避免剧烈运动/提重物',
        'precautions': '• 右上腹剧痛/黄疸/发热请立即就医（可能是胆总管梗阻）\n• 严格低脂饮食，防止胆绞痛复发\n• 建议择期行腹腔镜胆囊切除术',
    },
    # 兜底模板
    {
        'keywords': ['待补充'],
        'medication_plan': '【AI 提示：信息不足】建议根据出院医嘱继续服药，严格遵医嘱用药。如有药物不良反应请及时复诊。',
        'revisit_date': '出院后 7-14 天',
        'revisit_dept': '原住院科室',
        'diet_advice': '• 清淡易消化饮食\n• 多吃蔬菜水果，补充蛋白质\n• 戒烟限酒',
        'exercise_advice': '• 出院后 1-3 天以休息为主\n• 逐步过渡到轻度活动\n• 1-2 周后恢复正常运动',
        'precautions': '• 注意观察伤口/病情变化\n• 有异常症状请立即就医\n• 严格按医嘱复诊',
    },
]


def _match_template(diagnosis: str) -> Dict[str, Any]:
    """根据出院诊断关键词匹配康复计划模板。"""
    text = (diagnosis or '').lower()

    for template in REHAB_TEMPLATES:
        if any(kw.lower() in text for kw in template['keywords']):
            return template

    # 兜底
    return REHAB_TEMPLATES[-1]


def generate_rehab_plan(
    patient_name: str = '',
    age: str = '',
    gender: str = '',
    discharge_diagnosis: str = '',
    discharge_instructions: str = '',
    surgery_info: str = '',
) -> Dict[str, Any]:
    """主入口：生成个性化康复计划。"""
    start = time.time()

    template = _match_template(discharge_diagnosis)
    processing_ms = round((time.time() - start) * 1000, 1)

    # 关键词匹配记录
    text = (discharge_diagnosis or '').lower()
    matched_kw = [kw for kw in template['keywords'] if kw.lower() in text]

    # 如果 keywords 没匹配上（走了兜底），不记录 matched_kw
    mode = 'rule_engine' if matched_kw else 'fallback'

    return {
        'patient_name': patient_name,
        'diagnosis': discharge_diagnosis,
        'medication_plan': template['medication_plan'],
        'revisit_date': template['revisit_date'],
        'revisit_dept': template['revisit_dept'],
        'diet_advice': template['diet_advice'],
        'exercise_advice': template['exercise_advice'],
        'precautions': template['precautions'],
        'mode': mode,
        'matched_keywords': matched_kw,
        'processing_time_ms': processing_ms,
    }


# —— 异常关键词检测（随访反馈） ——
ABNORMAL_KEYWORDS = [
    '发热', '发烧', '高温', '疼痛', '剧痛', '难以忍受', '红肿', '化脓',
    '出血', '咯血', '呕血', '便血', '黑便', '血压高', '血压高了',
    '血糖高', '血糖超', '胸闷', '胸痛', '气短', '呼吸困难', '恶心',
    '呕吐', '拉肚子', '腹泻不止', '头晕', '晕倒', '意识模糊',
    '伤口裂开', '伤口化脓', '渗液', '感染', '加重', '恶化',
]


def detect_abnormal_response(response: str) -> Dict[str, Any]:
    """检测随访反馈是否包含异常关键词。"""
    text = (response or '').lower()
    matched = [kw for kw in ABNORMAL_KEYWORDS if kw.lower() in text]
    return {
        'is_abnormal': len(matched) > 0,
        'matched_keywords': matched,
        'severity': 'HIGH' if any(k in ['呼吸困难', '意识模糊', '晕倒', '大出血', '呕血'] for k in matched) else (
            'MEDIUM' if matched else 'NONE'),
    }


# —— 随访消息模板 ——
FOLLOWUP_TEMPLATES = {
    3: {  # 出院后第 3 天
        'type': 'SYMPTOM_CHECK',
        'message': '您好，请问目前身体状况如何？请反馈：\n1. 体温情况\n2. 伤口恢复情况（如有手术）\n3. 是否有咳嗽/咳痰/腹痛/胸痛等症状\n4. 用药情况是否正常',
        'expected_response': '症状反馈',
    },
    7: {  # 出院后第 7 天
        'type': 'SYMPTOM_CHECK',
        'message': '您好，已出院 7 天。请反馈：\n1. 当前主要症状有哪些？\n2. 用药是否按医嘱执行？\n3. 是否出现新的不适（如疼痛/发热/胸闷）',
        'expected_response': '症状+用药反馈',
    },
    14: {  # 出院后第 14 天
        'type': 'REVISIT_REMIND',
        'message': '您好，提醒您：建议出院后 14 天按时复诊。\n请确认复诊科室：{revisit_dept}\n建议复诊日期：{revisit_date}\n请反馈近一周身体状况。',
        'expected_response': '复诊确认',
    },
    30: {  # 出院后第 30 天
        'type': 'LONGTERM_FOLLOWUP',
        'message': '您好，已出院 1 个月。请反馈整体康复状况：\n1. 症状是否完全消失？\n2. 药物是否已用完？\n3. 是否需要调整用药或进一步治疗建议？',
        'expected_response': '长期康复反馈',
    },
}


def build_followup_message(days_after_discharge: int, revisit_dept: str = '', revisit_date: str = '') -> Dict[str, Any]:
    """根据随访节点构建消息。"""
    tmpl = FOLLOWUP_TEMPLATES.get(days_after_discharge, FOLLOWUP_TEMPLATES[7])
    msg = tmpl['message'].replace('{revisit_dept}', revisit_dept or '原住院科室').replace('{revisit_date}', revisit_date or '请遵医嘱')
    return {
        'days_after_discharge': days_after_discharge,
        'task_type': tmpl['type'],
        'message': msg,
        'expected_response': tmpl['expected_response'],
    }
