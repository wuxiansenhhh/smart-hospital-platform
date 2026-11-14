"""
AI 病历生成（双保险方案）：
  - 有 DEEPSEEK_API_KEY / DASHSCOPE_API_KEY 环境变量 → 调用真实大模型 API
  - 无 API Key → 规则引擎（关键词匹配 + 医学知识库模板）降级

双保险保证 demo 环境也能跑出 AI 效果；面试时可以切换真实 API 展示能力。
"""
import os
import json
import re
import time
from typing import Optional, Dict, Any

# ============================================================
# 诊断知识库（规则引擎用）—— 覆盖社区医院常见门诊场景
# ============================================================

# 症状关键词 → 诊断映射（每个关键词组对应一个诊断 + 权重）
SYMPTOM_RULES = [
    # —— 上呼吸道感染 ——
    {
        'keywords': ['发热', '发烧', '咳嗽', '咳', '咽痛', '嗓子痛', '流涕', '打喷嚏', '鼻塞'],
        'weight': 3,
        'diagnosis': '急性上呼吸道感染',
        'icd10': 'J06.9',
        'tags': ['respiratory', 'common'],
    },
    # —— 急性咽炎 ——
    {
        'keywords': ['咽痛', '咽部充血', '扁桃体肿大', '扁桃体化脓', '吞咽痛'],
        'weight': 3,
        'diagnosis': '急性咽炎',
        'icd10': 'J02.9',
        'tags': ['respiratory'],
    },
    # —— 急性支气管炎 ——
    {
        'keywords': ['咳嗽', '咳痰', '咳黄痰', '咳白痰', '双肺呼吸音粗', '啰音'],
        'weight': 3,
        'diagnosis': '急性支气管炎',
        'icd10': 'J20.9',
        'tags': ['respiratory'],
    },
    # —— 急性胃肠炎 ——
    {
        'keywords': ['腹痛', '腹泻', '拉肚子', '呕吐', '恶心', '水样便', '稀便'],
        'weight': 3,
        'diagnosis': '急性胃肠炎',
        'icd10': 'K52.9',
        'tags': ['digestive'],
    },
    # —— 高血压/头晕 ——
    {
        'keywords': ['高血压', '头晕', '头痛', '血压高', '血压升高', '面红'],
        'weight': 3,
        'diagnosis': '高血压病',
        'icd10': 'I10',
        'tags': ['cardio'],
    },
    # —— 胸闷胸痛（危急值） ——
    {
        'keywords': ['胸闷', '胸痛', '压榨', '濒死感', '大汗', '后背痛', '左臂痛'],
        'weight': 5,  # 危急值，权重最高
        'diagnosis': '急性冠心病事件（待排除心肌梗死）',
        'icd10': 'I20.9',
        'tags': ['cardio', 'urgent'],
    },
    # —— 糖尿病 ——
    {
        'keywords': ['糖尿病', '多饮', '多尿', '消瘦', '血糖高', '空腹血糖'],
        'weight': 3,
        'diagnosis': '2 型糖尿病',
        'icd10': 'E11',
        'tags': ['endocrine'],
    },
    # —— 外伤 ——
    {
        'keywords': ['外伤', '撞伤', '摔伤', '扭伤', '皮肤破损', '软组织肿胀', '出血'],
        'weight': 2,
        'diagnosis': '软组织损伤',
        'icd10': 'S30.9',
        'tags': ['trauma'],
    },
    # —— 过敏 ——
    {
        'keywords': ['皮疹', '瘙痒', '荨麻疹', '药疹', '过敏', '风团'],
        'weight': 2,
        'diagnosis': '急性荨麻疹（过敏反应）',
        'icd10': 'T78.3',
        'tags': ['immune'],
    },
    # —— 腹痛（胆道/消化系统） ——
    {
        'keywords': ['右上腹痛', '右上腹', '墨菲征', '恶心呕吐', '发热'],
        'weight': 4,
        'diagnosis': '急性胆囊炎',
        'icd10': 'K81.9',
        'tags': ['digestive'],
    },
]

# 诊断 → 治疗/检查/健康建议 模板（按 ICD-10 分组）
DIAGNOSIS_TEMPLATES = {
    'J06.9': {  # 急性上呼吸道感染
        'treatment_plan': '1. 对乙酰氨基酚片 0.5g po prn（体温 ≥ 38.5℃ 时）；\n2. 盐酸氨溴索片 30mg tid po；\n3. 复方板蓝根颗粒 10g tid po；\n4. 多饮水，注意休息。',
        'exam_suggestions': '血常规（五分类）、C反应蛋白（CRP）、胸部正位 DR（如咳嗽 > 3 天或出现气促）',
        'health_advice': '• 每日饮水 ≥ 2000ml\n• 避免辛辣刺激、油腻饮食\n• 保证 7-8 小时睡眠\n• 体温正常后 2-3 天可恢复工作学习',
        'referral': '否',
    },
    'J02.9': {  # 急性咽炎
        'treatment_plan': '1. 复方氯己定含漱液 10ml tid 含漱；\n2. 西地碘含片 1 片 qid 含服；\n3. 如血常规提示细菌感染：阿莫西林胶囊 0.5g tid po。',
        'exam_suggestions': '血常规（五分类）、C反应蛋白、咽拭子培养（如化脓明显）',
        'health_advice': '• 用淡盐水漱口保持口腔清洁\n• 避免大声说话、喊叫\n• 多饮水、清淡饮食',
        'referral': '否',
    },
    'J20.9': {  # 急性支气管炎
        'treatment_plan': '1. 盐酸氨溴索片 30mg tid po；\n2. 复方甘草片 2 片 tid po（干咳时）；\n3. 阿莫西林胶囊 0.5g tid po（如血常规提示细菌感染）；\n4. 多饮水稀释痰液。',
        'exam_suggestions': '血常规、C反应蛋白、胸部正位 DR、听诊复查',
        'health_advice': '• 避免吸烟及二手烟环境\n• 室内保持适度湿度（40%-60%）\n• 每日饮水 ≥ 2000ml\n• 清淡饮食',
        'referral': '否',
    },
    'K52.9': {  # 急性胃肠炎
        'treatment_plan': '1. 蒙脱石散 3g tid po（首剂加倍）；\n2. 口服补液盐Ⅲ 按说明书冲调服用；\n3. 双歧杆菌三联活菌胶囊 2 粒 tid po；\n4. 剧烈呕吐可加：甲氧氯普胺片 5-10mg po。',
        'exam_suggestions': '血常规、大便常规+潜血、电解质（钠/钾/氯）',
        'health_advice': '• 清淡流质饮食，避免牛奶、豆浆等产气食物\n• 注意手部卫生，便后洗净\n• 如出现脱水征象（皮肤弹性差/眼窝凹陷）请立即复诊',
        'referral': '否（严重脱水需门诊输液）',
    },
    'I10': {  # 高血压病
        'treatment_plan': '1. 苯磺酸氨氯地平片 5mg qd po（长效 CCB）；\n2. 监测血压：早 8:00 / 晚 20:00 各测 1 次并记录；\n3. 2 周后复诊，根据血压调整剂量。',
        'exam_suggestions': '肝肾功能、电解质、血脂四项、心电图、眼底检查（评估高血压性视网膜病变）',
        'health_advice': '• 每日盐摄入 < 5g（约一啤酒瓶盖）\n• 戒烟限酒，避免情绪激动\n• 每周 ≥ 5 次有氧运动（散步/快走/骑车 30min）\n• 保持体重 BMI < 24',
        'referral': '否（血压持续 ≥ 180/110 mmHg 需转诊心内科）',
    },
    'I20.9': {  # 急性冠心病事件
        'treatment_plan': '【紧急处理，建议立即转诊心内科】\n1. 阿司匹林肠溶片 300mg 嚼服（首次剂量）；\n2. 硝酸甘油片 0.5mg 舌下含服（如血压允许、无青光眼）；\n3. 绝对卧床休息，吸氧；\n4. 立即联系心内科会诊 / 120 转诊。',
        'exam_suggestions': '【急诊必做】十二导联常规心电图、心肌酶谱（CK-MB / cTnI / cTnT）、肌钙蛋白、D-二聚体、胸部 CT 平扫（排除主动脉夹层）',
        'health_advice': '• 绝对卧床休息，避免任何体力活动\n• 保持情绪平稳，避免激动\n• 立即拨打 120 或转诊至有 PCI 能力的上级医院',
        'referral': '【紧急】立即转诊至心内科 / 胸痛中心',
    },
    'E11': {  # 2 型糖尿病
        'treatment_plan': '1. 二甲双胍片 0.5g bid po（随餐服用）；\n2. 监测空腹血糖及餐后 2h 血糖，记录血糖日记；\n3. 4 周后复诊，必要时加用磺脲类或胰岛素。',
        'exam_suggestions': '糖化血红蛋白（HbA1c）、肝肾功能、血脂四项、尿微量白蛋白/肌酐比值（早期肾病筛查）、眼底检查',
        'health_advice': '• 饮食控制：碳水化合物占 50-60%，低盐低脂\n• 规律有氧运动：每日 30-45min，每周 ≥ 5 次\n• 每次进食后测血糖 2h\n• 注意足部护理，每日检查有无破损',
        'referral': '否（HbA1c 持续 ≥ 9% 或出现酮症需转诊内分泌科）',
    },
    'S30.9': {  # 软组织损伤
        'treatment_plan': '1. 伤后 24-48h：冷敷，每次 15-20min，间隔 2-3h；\n2. 48h 后：热敷 + 外用云南白药喷雾剂 / 双氯芬酸二乙胺乳膏；\n3. 疼痛明显可口服布洛芬 0.2g prn（饭后）。',
        'exam_suggestions': 'X 线检查（如活动受限明显或怀疑骨折）、体格检查',
        'health_advice': '• 急性期避免按摩、推拿、热敷\n• 抬高患肢有助于消肿\n• 如出现麻木、无力或关节不稳请复诊',
        'referral': '否（疑似骨折/脱位需转诊骨科）',
    },
    'T78.3': {  # 过敏反应
        'treatment_plan': '1. 氯雷他定片 10mg qd po；\n2. 炉甘石洗剂 外用 tid；\n3. 严重过敏（喉头水肿/呼吸困难）：肾上腺素 0.5mg 肌注 + 泼尼松 30mg iv；\n4. 记录可疑过敏原，避免再次接触。',
        'exam_suggestions': '血常规（嗜酸性粒细胞计数）、血清总 IgE、过敏原检测（病情稳定后）',
        'health_advice': '• 避免接触已知过敏原\n• 外出随身备过敏药（如氯雷他定）\n• 如出现喉头水肿、呼吸困难、血压下降请立即拨打 120',
        'referral': '否（出现严重过敏反应需急诊处理）',
    },
    'K81.9': {  # 急性胆囊炎
        'treatment_plan': '【建议转诊肝胆外科】\n1. 禁食、胃肠减压；\n2. 头孢呋辛酯 1.5g iv q8h + 甲硝唑 0.5g iv q8h；\n3. 山莨菪碱 10mg ivgtt 解痉止痛；\n4. 静脉补液纠正水电解质紊乱。',
        'exam_suggestions': '血常规、肝肾功能（ALP/GGT/胆红素）、腹部 B 超、腹部 CT（必要时）、心电图',
        'health_advice': '• 急性期严格禁食\n• 疼痛缓解后从清淡流质开始逐步过渡\n• 低脂饮食，避免暴饮暴食\n• 建议行腹腔镜胆囊切除术（择期）',
        'referral': '建议转诊至肝胆外科 / 普外科，择期手术',
    },
}

# 兜底模板（无法匹配任何规则时）
FALLBACK_TEMPLATE = {
    'treatment_plan': '【AI 提示：信息不足】建议补充更多病史细节后再次生成。初步处理原则：注意休息，多饮水，症状加重请及时复诊。',
    'exam_suggestions': '建议根据临床表现酌情选择：血常规、C反应蛋白、肝肾功能、胸片/胸部 CT（必要时）',
    'health_advice': '• 注意休息，避免劳累\n• 清淡饮食，多饮水\n• 密切观察症状变化，如有加重请立即就医',
    'referral': '否（请医生根据临床判断是否需要转诊）',
}


# ============================================================
# 规则引擎：关键词匹配 → 选出最可能诊断
# ============================================================

def _match_by_rules(chief_complaint: str, present_illness: str, physical_exam: str) -> Dict[str, Any]:
    """在症状关键词库中匹配，返回得分最高的诊断 + 模板。"""
    text = ' '.join([chief_complaint or '', present_illness or '', physical_exam or '']).lower()

    scored = []
    for rule in SYMPTOM_RULES:
        matches = sum(1 for kw in rule['keywords'] if kw.lower() in text)
        if matches > 0:
            score = rule['weight'] + matches
            scored.append((score, rule))

    if not scored:
        return None, FALLBACK_TEMPLATE

    # 取得分最高的
    scored.sort(key=lambda x: x[0], reverse=True)
    best_score, best_rule = scored[0]

    # 找出匹配到的关键词用于日志/可解释性
    matched_kws = [kw for kw in best_rule['keywords'] if kw.lower() in text]
    template = DIAGNOSIS_TEMPLATES.get(best_rule['icd10'], FALLBACK_TEMPLATE)

    return {
        'diagnosis': f"{best_rule['diagnosis']}（{best_rule['icd10']}）",
        'matched_keywords': matched_kws,
        'rule_score': best_score,
        'urgent': 'urgent' in best_rule.get('tags', []),
        **template,
    }, best_rule.get('icd10')


# ============================================================
# DeepSeek LLM 调用（可选：用户配置 API key 后自动启用）
# ============================================================

def _build_llm_prompt(patient_name: str, age: str, gender: str,
                      chief_complaint: str, present_illness: str, physical_exam: str) -> str:
    return f"""你是一位经验丰富的临床医生，请根据以下患者信息生成门诊病历草稿。

患者信息：
- 姓名：{patient_name or '未知'}
- 年龄：{age or '未知'}
- 性别：{gender or '未知'}

主诉：{chief_complaint or '未填写'}
现病史：{present_illness or '未填写'}
体格检查：{physical_exam or '未填写'}

请按以下 JSON 格式输出，不要包含任何其他文字：
{{
  "diagnosis": "初步诊断（含 ICD-10 编码建议）",
  "treatment_plan": "治疗建议（药品名称、剂量、用法）",
  "exam_suggestions": "建议检查项目",
  "health_advice": "健康建议",
  "referral": "是否需要转诊（是/否，如是请注明科室）"
}}"""


def _call_deepseek(prompt: str) -> Optional[Dict[str, Any]]:
    """调用 DeepSeek Chat API。返回解析后的 dict，失败返回 None。"""
    try:
        import requests as req_mod
    except ImportError:
        return None

    api_key = os.environ.get('DEEPSEEK_API_KEY')
    if not api_key:
        return None

    try:
        resp = req_mod.post(
            'https://api.deepseek.com/v1/chat/completions',
            headers={
                'Authorization': f'Bearer {api_key}',
                'Content-Type': 'application/json',
            },
            json={
                'model': 'deepseek-chat',
                'messages': [
                    {'role': 'system', 'content': '你是一位严谨的临床医生，输出严格 JSON 格式。'},
                    {'role': 'user', 'content': prompt},
                ],
                'temperature': 0.3,
                'max_tokens': 800,
            },
            timeout=15,
        )
        if resp.status_code != 200:
            return None
        data = resp.json()
        content = data['choices'][0]['message']['content'].strip()

        # 从内容中截取 JSON（防止 LLM 输出包裹 ```json``` 或解释文字）
        json_match = re.search(r'\{.*\}', content, re.DOTALL)
        if json_match:
            content = json_match.group(0)
        return json.loads(content)

    except Exception as e:
        print(f"[medical_record] DeepSeek 调用失败: {e}")
        return None


# ============================================================
# 主入口：规则引擎 or LLM
# ============================================================

def generate_medical_record(
    patient_name: str = '',
    age: str = '',
    gender: str = '',
    chief_complaint: str = '',
    present_illness: str = '',
    physical_exam: str = '',
) -> Dict[str, Any]:
    """
    生成 AI 病历草稿。优先走 LLM（配置 API key 时），降级走规则引擎。
    返回 dict 包含 diagnosis / treatment_plan / exam_suggestions / health_advice / referral / mode 等字段。
    """
    start = time.time()

    # —— 有 API Key：尝试调用 LLM ——
    has_api_key = bool(os.environ.get('DEEPSEEK_API_KEY') or os.environ.get('DASHSCOPE_API_KEY'))
    llm_used = False

    if has_api_key:
        prompt = _build_llm_prompt(patient_name, age, gender, chief_complaint, present_illness, physical_exam)
        llm_result = _call_deepseek(prompt)
        if llm_result and llm_result.get('diagnosis'):
            llm_used = True
            result = {
                'diagnosis': llm_result.get('diagnosis', '待补充'),
                'treatment_plan': llm_result.get('treatment_plan', '待补充'),
                'exam_suggestions': llm_result.get('exam_suggestions', '待补充'),
                'health_advice': llm_result.get('health_advice', '待补充'),
                'referral': llm_result.get('referral', '否'),
                'mode': 'llm_deepseek',
                'matched_keywords': [],
                'processing_time_ms': round((time.time() - start) * 1000, 1),
            }
            return result

    # —— 降级：规则引擎 ——
    rule_result, icd10 = _match_by_rules(chief_complaint, present_illness, physical_exam)
    if rule_result:
        rule_result['mode'] = 'rule_engine'
        rule_result['processing_time_ms'] = round((time.time() - start) * 1000, 1)
        return rule_result

    # 兜底模板
    return {
        'diagnosis': '待补充（请医生根据临床综合判断）',
        **FALLBACK_TEMPLATE,
        'mode': 'fallback',
        'processing_time_ms': round((time.time() - start) * 1000, 1),
    }
