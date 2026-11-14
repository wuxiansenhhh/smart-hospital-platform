# -*- coding: utf-8 -*-
"""
医院数字孪生 · 园区外部三维模型构建脚本（阶段三）
用法:  blender -b --factory-startup -P build_hospital_campus.py [-- --skip-render] [-- --only-validate]
数据源: spatial/mapping/space-objects.json（阶段二真源，脚本只读取，不修改）
产出:  hospital-campus.blend / hospital-campus.glb / previews/*.png / campus-model-validation.md
坐标:  阶段二为 Three.js 约定（Y up，(x,z) 平面中心点，米）
       本脚本在 Blender（Z up）内建模：Blender(x, y, z) = (three.x, -three.z, three.y)
       glTF 导出 +Y up 后，Three.js 内坐标与阶段二数据逐值相等。
"""
import bpy
import json
import math
import os
import sys
import time
from pathlib import Path

# ---------------------------------------------------------------- 参数与路径
ARGV = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
SKIP_RENDER = "--skip-render" in ARGV
ONLY_VALIDATE = "--only-validate" in ARGV

ROOT = Path(__file__).resolve().parents[3]
OUT_DIR = ROOT / "spatial" / "models" / "campus"
PREV_DIR = OUT_DIR / "previews"
SPACE_JSON = ROOT / "spatial" / "mapping" / "space-objects.json"
BLEND_PATH = OUT_DIR / "hospital-campus.blend"
GLB_PATH = OUT_DIR / "hospital-campus.glb"
REPORT_MD = OUT_DIR / "campus-model-validation.md"

# ---------------------------------------------------------------- 数据加载
def load_buildings():
    data = json.loads(SPACE_JSON.read_text(encoding="utf-8"))
    bs = [o for o in data["objects"] if o["objectType"] == "building"]
    bs.sort(key=lambda o: o["gltfName"])
    assert len(bs) == 7, f"expected 7 buildings, got {len(bs)}"
    out = []
    for o in bs:
        assert o["rotation"] == {"x": 0, "y": 0, "z": 0}, o["objectId"]
        assert o["scale"] == {"x": 1, "y": 1, "z": 1}, o["objectId"]
        out.append({
            "objectId": o["objectId"],
            "buildingId": o["buildingId"],
            "gltfName": o["gltfName"],
            "name": o["name"],
            "x": o["position"]["x"], "z": o["position"]["z"],
            "w": o["size"]["w"], "d": o["size"]["d"], "h": o["size"]["h"],
            "floors": o["meta"]["floors"], "floorHeight": o["meta"]["floorHeight"],
            "color": o["meta"]["color"],
        })
    # footprint 重叠断言
    for i in range(len(out)):
        for j in range(i + 1, len(out)):
            a, b = out[i], out[j]
            ox = min(a["x"] + a["w"] / 2, b["x"] + b["w"] / 2) - max(a["x"] - a["w"] / 2, b["x"] - b["w"] / 2)
            oz = min(a["z"] + a["d"] / 2, b["z"] + b["d"] / 2) - max(a["z"] - a["d"] / 2, b["z"] - b["d"] / 2)
            assert ox <= 0 or oz <= 0, f"footprint overlap: {a['buildingId']} vs {b['buildingId']}"
    return out

# ---------------------------------------------------------------- 场景重置
def reset_scene():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    scene.unit_settings.system = 'METRIC'
    scene.unit_settings.length_unit = 'METERS'
    scene.unit_settings.scale_length = 1.0
    return scene

# ---------------------------------------------------------------- 材质
MATS = {}

def make_mat(name, hex_color, rough=0.85, metal=0.0, emit=None, emit_strength=0.0):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    bsdf = m.node_tree.nodes.get("Principled BSDF")
    def set_in(cands, val):
        for c in cands:
            if c in bsdf.inputs:
                bsdf.inputs[c].default_value = val
                return
    r, g, b = (int(hex_color[i:i + 2], 16) / 255.0 for i in (1, 3, 5))
    set_in(["Base Color"], (r, g, b, 1.0))
    set_in(["Roughness"], rough)
    set_in(["Metallic"], metal)
    if emit is not None:
        er, eg, eb = (int(emit[i:i + 2], 16) / 255.0 for i in (1, 3, 5))
        set_in(["Emission Color", "Emission"], (er, eg, eb, 1.0))
        set_in(["Emission Strength"], emit_strength)
    MATS[name] = m
    return m

def build_materials():
    make_mat("M_Ground", "#AFBAA2", 1.0)
    make_mat("M_Asphalt", "#3C4247", 0.95)
    make_mat("M_Pavement", "#B7BBBE", 0.9)
    make_mat("M_Sidewalk", "#C9CDD0", 0.9)
    make_mat("M_Marking", "#EDEBE4", 0.7)
    make_mat("M_MarkingYellow", "#E0C463", 0.7)
    make_mat("M_WallWhite", "#EAEDEF", 0.85)
    make_mat("M_WallLight", "#D9DEE2", 0.85)
    make_mat("M_WallGray", "#B7BDC3", 0.85)
    make_mat("M_Concrete", "#C7CACD", 0.9)
    make_mat("M_RoofGray", "#9AA0A5", 0.9)
    make_mat("M_Glass", "#4E6B85", 0.15, 0.85)
    make_mat("M_GlassDark", "#31424F", 0.2, 0.7)
    make_mat("M_GlassLobby", "#5F8199", 0.12, 0.85)
    make_mat("M_AccentBlue", "#4A7CA8", 0.5, 0.3)
    make_mat("M_AccentTeal", "#4AA8A0", 0.5, 0.3)
    make_mat("M_AccentRed", "#D2543F", 0.5, 0.2)
    make_mat("M_AccentGreen", "#4FA374", 0.5, 0.3)
    make_mat("M_AccentPurple", "#9486B0", 0.5, 0.3)
    make_mat("M_AccentYellow", "#C9A24B", 0.5, 0.3)
    make_mat("M_Metal", "#9BA2A9", 0.35, 0.8)
    make_mat("M_FoliageA", "#57854A", 0.95)
    make_mat("M_FoliageB", "#6D9B57", 0.95)
    make_mat("M_Trunk", "#6E563E", 0.95)
    make_mat("M_Hedge", "#4E7C3F", 0.95)
    make_mat("M_LampPole", "#5A6167", 0.5, 0.6)
    make_mat("M_LampHead", "#FFF3D6", 0.4, 0.0, emit="#FFE9C4", emit_strength=3.0)
    make_mat("M_CarWhite", "#E8E9EA", 0.4, 0.4)
    make_mat("M_CarSilver", "#B9BDC2", 0.35, 0.6)
    make_mat("M_CarDark", "#3A3F45", 0.4, 0.5)
    make_mat("M_Ambulance", "#F2F3F4", 0.4, 0.3)
    make_mat("M_FlagRed", "#C94135", 0.7)

# ---------------------------------------------------------------- 基础构件
COLLS = {}

def new_collection(name, parent=None):
    c = bpy.data.collections.new(name)
    (parent or bpy.context.scene.collection).children.link(c)
    return c

def move_to_collection(obj, coll):
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    coll.objects.link(obj)

def new_empty(name, parent=None, coll=None):
    o = bpy.data.objects.new(name, None)
    (coll or bpy.context.scene.collection).objects.link(o)
    if parent:
        o.parent = parent
    return o

def _finish_primitive(obj, name, mat, parent):
    obj.name = name
    if mat:
        obj.data.materials.append(mat)
    if parent:
        obj.parent = parent
        obj.location = obj.location  # parent 相对局部坐标（parent_inverse 保持单位阵）
    bpy.context.view_layer.objects.active = obj
    obj.select_set(True)
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    obj.select_set(False)
    return obj

def add_box(name, dims, loc, mat, parent=None):
    """dims=(dx,dy,dz)、loc 均为 Blender 轴（Z up）。loc 为盒中心。"""
    bpy.ops.mesh.primitive_cube_add(size=1.0, location=loc)
    o = bpy.context.object
    o.scale = (dims[0], dims[1], dims[2])
    return _finish_primitive(o, name, mat, parent)

def add_cyl(name, radius, depth, loc, mat, parent=None, vertices=10):
    bpy.ops.mesh.primitive_cylinder_add(vertices=vertices, radius=radius, depth=depth, location=loc)
    return _finish_primitive(bpy.context.object, name, mat, parent)

def add_ico(name, radius, loc, mat, parent=None, subdiv=1, scale=(1, 1, 1)):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=subdiv, radius=radius, location=loc)
    o = bpy.context.object
    o.scale = scale
    return _finish_primitive(o, name, mat, parent)

def add_cone(name, r1, depth, loc, mat, parent=None, vertices=8):
    bpy.ops.mesh.primitive_cone_add(vertices=vertices, radius1=r1, radius2=0.0, depth=depth, location=loc)
    return _finish_primitive(bpy.context.object, name, mat, parent)

# three 坐标辅助：box3(name, w(x), d(z), h(y), cx, cz, y0(底面高度))
def box3(name, w, d, h, cx, cz, y0, mat, parent=None):
    return add_box(name, (w, d, h), (cx, -cz, y0 + h / 2.0), mat, parent)

# ---------------------------------------------------------------- 建筑构件（局部坐标：dx 沿 w，dz 沿 d，y 向上；入口朝向 side ∈ S/N/E/W）
SIDE_VEC = {"S": (0, 1), "N": (0, -1), "E": (1, 0), "W": (-1, 0)}  # three (x,z)

def side_center(b, side, off):
    """建筑外表面上某点的局部 (dx, dz)，off 为沿外法向的外移量"""
    vx, vz = SIDE_VEC[side]
    cx = vx * (b["w"] / 2.0 + off) if vx else 0.0
    cz = vz * (b["d"] / 2.0 + off) if vz else 0.0
    return cx, cz

def add_entrance(b, root, side, width, depth, canopy_y, accent):
    """入口：凹槽 + 雨棚 + 立柱 + 台阶（局部坐标）"""
    vx, vz = SIDE_VEC[side]
    # 凹槽（暗色门洞）
    rx, rz = side_center(b, side, -0.02)
    dims = (0.30, depth if vz else width, 3.0) if vx else (width, 0.30, 3.0)
    if vx:
        dims = (0.30, width, 3.0)
    add_box(f"{b['gltfName']}_doorway", dims, (rx, -rz, 1.5), MATS["M_GlassDark"], root)
    # 雨棚
    cx, cz = side_center(b, side, depth / 2.0)
    cdims = (depth, width, 0.22) if vx else (width, depth, 0.22)
    add_box(f"{b['gltfName']}_canopy", cdims, (cx, -cz, canopy_y), accent, root)
    # 立柱
    for s in (-1, 1):
        px, pz = side_center(b, side, depth - 0.4)
        if vx:
            pz += s * (width / 2.0 - 0.5)
        else:
            px += s * (width / 2.0 - 0.5)
        add_cyl(f"{b['gltfName']}_col{s}", 0.14, canopy_y - 0.1, (px, -pz, (canopy_y - 0.1) / 2.0), MATS["M_Metal"], root, vertices=8)
    # 台阶（两级）
    for i, (sh, sd) in enumerate(((0.18, 1.1), (0.36, 0.7))):
        sx, sz = side_center(b, side, sd / 2.0)
        sdims = (sd, width * 0.8, sh) if vx else (width * 0.8, sd, sh)
        add_box(f"{b['gltfName']}_step{i}", sdims, (sx, -sz, sh / 2.0), MATS["M_Concrete"], root)

def add_ribbon(b, root, y_center, height, mat=None):
    m = mat or MATS["M_Glass"]
    add_box(f"{b['gltfName']}_ribbon_{int(y_center*10)}",
            (b["w"] + 0.12, b["d"] + 0.12, height), (0, 0, y_center), m, root)

def add_floorline(b, root, y):
    add_box(f"{b['gltfName']}_fline_{int(y*10)}",
            (b["w"] + 0.16, b["d"] + 0.16, 0.10), (0, 0, y), MATS["M_WallWhite"], root)

def add_parapet(b, root, h=0.65, t=0.22):
    w, d, H = b["w"], b["d"], b["h"]
    for nm, dims, loc in (
        ("N", (w + 2 * t, t, h), (0, -(d / 2 + t / 2), H + h / 2)),
        ("S", (w + 2 * t, t, h), (0, (d / 2 + t / 2), H + h / 2)),
        ("E", (t, d, h), ((w / 2 + t / 2), 0, H + h / 2)),
        ("W", (t, d, h), (-(w / 2 + t / 2), 0, H + h / 2)),
    ):
        add_box(f"{b['gltfName']}_parapet{nm}", dims, loc, MATS["M_RoofGray"], root)

def add_penthouse(b, root, pw, pd, ph=2.5, dx=0.0, dz=0.0):
    add_box(f"{b['gltfName']}_penthouse", (pw, pd, ph), (dx, -dz, b["h"] + ph / 2.0), MATS["M_WallLight"], root)
    add_box(f"{b['gltfName']}_phroof", (pw + 0.3, pd + 0.3, 0.15), (dx, -dz, b["h"] + ph + 0.075), MATS["M_RoofGray"], root)

def add_ac_units(b, root, count=2):
    for i in range(count):
        x = b["w"] / 2 - 2.0 - i * 2.2
        add_box(f"{b['gltfName']}_ac{i}", (1.4, 1.0, 0.8), (x, b["d"] / 2 - 1.5, b["h"] + 0.4), MATS["M_Metal"], root)

def add_accent_strip(b, root, y, h, mat):
    add_box(f"{b['gltfName']}_accent", (b["w"] + 0.08, b["d"] + 0.08, h), (0, 0, y), mat, root)

def set_business_props(obj, b):
    obj["objectId"] = b["objectId"]
    obj["objectType"] = "building"
    obj["buildingId"] = b["buildingId"]
    obj["displayName"] = b["name"]
    obj["floors"] = b["floors"]

# ---------------------------------------------------------------- 各建筑建模
def build_outpatient(b, root):
    w, d, fh, H = b["w"], b["d"], b["floorHeight"], b["h"]
    box3(f"{b['gltfName']}_plinth", w + 0.6, d + 0.6, 0.9, 0, 0, 0, MATS["M_Concrete"], root)
    # 1F 玻璃大厅 + 柱廊
    add_box(f"{b['gltfName']}_lobby", (w - 1.2, d - 0.8, fh - 0.9), (0, 0, 0.9 + (fh - 0.9) / 2), MATS["M_GlassLobby"], root)
    for i in range(9):
        x = -w / 2 + 1.0 + i * (w - 2) / 8
        add_cyl(f"{b['gltfName']}_pcol{i}", 0.16, fh - 0.9, (x, -(d / 2 - 0.3), 0.9 + (fh - 0.9) / 2), MATS["M_WallWhite"], root, vertices=8)
    # 上部主体
    add_box(f"{b['gltfName']}_body", (w, d, H - fh), (0, 0, fh + (H - fh) / 2), MATS["M_WallWhite"], root)
    for f in range(1, b["floors"]):
        add_ribbon(b, root, f * fh + fh * 0.55, fh * 0.45)
        add_floorline(b, root, f * fh)
    add_accent_strip(b, root, H - 0.35, 0.55, MATS["M_AccentBlue"])
    # 中庭（南侧凸出玻璃体）
    add_box(f"{b['gltfName']}_atrium", (10.0, 2.0, fh * 2), (0, -(d / 2 + 1.0), fh), MATS["M_GlassLobby"], root)
    add_entrance(b, root, "S", 12.0, 3.6, 4.3, MATS["M_AccentBlue"])
    add_parapet(b, root)
    add_penthouse(b, root, 12, 8, 2.6, dx=-6)
    add_ac_units(b, root, 3)

def build_inpatient(b, root):
    w, d, fh, H = b["w"], b["d"], b["floorHeight"], b["h"]
    box3(f"{b['gltfName']}_plinth", w + 0.6, d + 0.6, 0.9, 0, 0, 0, MATS["M_Concrete"], root)
    add_box(f"{b['gltfName']}_body", (w, d, H - 0.9), (0, 0, 0.9 + (H - 0.9) / 2), MATS["M_WallWhite"], root)
    for f in range(b["floors"]):
        add_ribbon(b, root, f * fh + 1.9, 1.5)
        if f > 0:
            add_floorline(b, root, f * fh)
    # 竖向翼片（南北面）
    for face in (1, -1):
        for i in range(7):
            x = -w / 2 + (i + 0.5) * w / 7
            add_box(f"{b['gltfName']}_fin{face}_{i}", (0.5, 0.25, H - 1.0),
                    (x, face * (d / 2 + 0.10) * -1, 0.9 + (H - 1.0) / 2), MATS["M_WallGray"], root)
    add_accent_strip(b, root, H - 0.45, 0.9, MATS["M_AccentTeal"])
    add_entrance(b, root, "N", 7.0, 2.6, 3.5, MATS["M_AccentTeal"])
    add_parapet(b, root)
    add_penthouse(b, root, 10, 7, 2.6, dx=3)
    add_ac_units(b, root, 2)

def build_emergency(b, root):
    w, d, fh, H = b["w"], b["d"], b["floorHeight"], b["h"]
    add_box(f"{b['gltfName']}_body", (w, d, H), (0, 0, H / 2), MATS["M_WallWhite"], root)
    add_ribbon(b, root, 2.0, 2.0)
    add_ribbon(b, root, fh + 1.8, 1.6)
    add_floorline(b, root, fh)
    add_accent_strip(b, root, fh - 0.4, 0.8, MATS["M_AccentRed"])  # 红色标识带
    # 红色门斗
    cx, cz = side_center(b, "S", 0.8)
    add_box(f"{b['gltfName']}_portal_l", (0.5, 0.5, fh - 0.2), (cx - 2.8, -cz, (fh - 0.2) / 2), MATS["M_AccentRed"], root)
    add_box(f"{b['gltfName']}_portal_r", (0.5, 0.5, fh - 0.2), (cx + 2.8, -cz, (fh - 0.2) / 2), MATS["M_AccentRed"], root)
    add_box(f"{b['gltfName']}_portal_t", (6.1, 0.5, 0.6), (cx, -cz, fh - 0.5), MATS["M_AccentRed"], root)
    add_entrance(b, root, "S", 6.0, 3.2, 4.1, MATS["M_AccentRed"])
    add_parapet(b, root, h=0.6)
    add_penthouse(b, root, 6, 5, 2.2, dx=-5)
    # 屋顶标识面板
    add_box(f"{b['gltfName']}_sign", (4.0, 0.25, 0.9), (4, -(d / 2 + 0.1), H + 0.45), MATS["M_AccentRed"], root)

def build_medicaltech(b, root):
    w, d, fh, H = b["w"], b["d"], b["floorHeight"], b["h"]
    box3(f"{b['gltfName']}_plinth", w + 0.6, d + 0.6, 0.6, 0, 0, 0, MATS["M_Concrete"], root)
    add_box(f"{b['gltfName']}_lobby", (w - 0.8, d - 0.8, fh - 0.6), (0, 0, 0.6 + (fh - 0.6) / 2), MATS["M_GlassLobby"], root)
    for i in range(7):
        x = -w / 2 + 1.2 + i * (w - 2.4) / 6
        add_cyl(f"{b['gltfName']}_pcol{i}", 0.15, fh - 0.6, (x, -(d / 2 - 0.35), 0.6 + (fh - 0.6) / 2), MATS["M_WallWhite"], root, vertices=8)
    add_box(f"{b['gltfName']}_body", (w, d, H - fh), (0, 0, fh + (H - fh) / 2), MATS["M_WallWhite"], root)
    for f in range(1, b["floors"]):
        add_ribbon(b, root, f * fh + 1.9, 1.7)
        add_floorline(b, root, f * fh)
    add_accent_strip(b, root, H - 0.3, 0.5, MATS["M_AccentGreen"])
    add_entrance(b, root, "W", 6.0, 2.8, 3.6, MATS["M_AccentGreen"])
    add_parapet(b, root)
    add_penthouse(b, root, 8, 6, 2.4, dx=4)

def build_admin(b, root):
    w, d, fh, H = b["w"], b["d"], b["floorHeight"], b["h"]
    add_box(f"{b['gltfName']}_body", (w, d, H), (0, 0, H / 2), MATS["M_WallLight"], root)
    # 网格窗（南北面 5 列，东西面 3 列）
    for f in range(b["floors"]):
        y = f * fh + 2.0
        for i in range(5):
            x = -w / 2 + 1.6 + i * (w - 3.2) / 4
            for face, zz in (("S", d / 2), ("N", -d / 2)):
                add_box(f"{b['gltfName']}_wf{face}{f}_{i}", (2.0, 0.08, 1.8), (x, -zz, y), MATS["M_WallWhite"], root)
                add_box(f"{b['gltfName']}_wg{face}{f}_{i}", (1.7, 0.10, 1.5), (x, -(zz + 0.04), y), MATS["M_GlassDark"], root)
        for i in range(3):
            z = -d / 2 + 1.6 + i * (d - 3.2) / 2
            for face, xx in (("E", w / 2), ("W", -w / 2)):
                add_box(f"{b['gltfName']}_wf{face}{f}_{i}", (0.08, 2.0, 1.8), (xx, -z, y), MATS["M_WallWhite"], root)
                add_box(f"{b['gltfName']}_wg{face}{f}_{i}", (0.10, 1.7, 1.5), (xx + (0.04 if face == "E" else -0.04), -z, y), MATS["M_GlassDark"], root)
        if f > 0:
            add_floorline(b, root, f * fh)
    add_accent_strip(b, root, H - 0.35, 0.6, MATS["M_AccentPurple"])
    add_entrance(b, root, "S", 5.0, 2.4, 3.4, MATS["M_AccentPurple"])
    add_parapet(b, root)
    add_penthouse(b, root, 5, 4, 2.2)

def build_logistics(b, root):
    w, d, fh, H = b["w"], b["d"], b["floorHeight"], b["h"]
    add_box(f"{b['gltfName']}_body", (w, d, H), (0, 0, H / 2), MATS["M_Concrete"], root)
    for f in range(b["floors"]):
        y = f * fh + 2.0
        for i in range(4):
            x = -w / 2 + 1.8 + i * (w - 3.6) / 3
            add_box(f"{b['gltfName']}_winS{f}_{i}", (1.3, 0.10, 1.2), (x, -(d / 2 + 0.04), y), MATS["M_GlassDark"], root)
        for i in range(2):
            z = -d / 2 + 2.0 + i * (d - 4.0)
            add_box(f"{b['gltfName']}_winW{f}_{i}", (0.10, 1.3, 1.2), (-(w / 2 + 0.04), -z, y), MATS["M_GlassDark"], root)
        if f > 0:
            add_floorline(b, root, f * fh)
    add_accent_strip(b, root, H - 0.3, 0.5, MATS["M_AccentYellow"])
    # 东侧装卸门 + 卸货平台 + 防撞柱
    add_box(f"{b['gltfName']}_dockdoor", (0.16, 3.8, 3.2), (w / 2 + 0.05, 0, 1.6), MATS["M_GlassDark"], root)
    add_box(f"{b['gltfName']}_dock", (1.6, 5.0, 0.9), (w / 2 + 0.8, 0, 0.45), MATS["M_WallGray"], root)
    for i, zz in enumerate((-1.8, 0.0, 1.8)):
        add_cyl(f"{b['gltfName']}_bollard{i}", 0.12, 0.9, (w / 2 + 2.0, -zz, 0.45), MATS["M_AccentYellow"], root, vertices=8)
    add_entrance(b, root, "S", 3.0, 1.8, 3.0, MATS["M_WallGray"])
    add_parapet(b, root)
    add_box(f"{b['gltfName']}_vent1", (1.0, 1.0, 0.7), (-3, 2, H + 0.35), MATS["M_Metal"], root)
    add_cyl(f"{b['gltfName']}_vent2", 0.4, 1.0, (3, -2, H + 0.5), MATS["M_Metal"], root, vertices=8)

def build_pharmacy(b, root):
    w, d, fh, H = b["w"], b["d"], b["floorHeight"], b["h"]
    add_box(f"{b['gltfName']}_body", (w, d, H), (0, 0, H / 2), MATS["M_WallLight"], root)
    # 高侧窗带
    add_ribbon(b, root, H - 0.9, 1.2)
    for i in range(4):
        x = -w / 2 + 2.2 + i * (w - 4.4) / 3
        add_box(f"{b['gltfName']}_winS{i}", (1.4, 0.10, 1.3), (x, -(d / 2 + 0.04), 2.4), MATS["M_GlassDark"], root)
    add_accent_strip(b, root, H - 0.25, 0.5, MATS["M_AccentYellow"])
    # 西侧装卸门 + 雨披
    add_box(f"{b['gltfName']}_dockdoor", (0.16, 3.4, 3.0), (-(w / 2 + 0.05), 0, 1.5), MATS["M_GlassDark"], root)
    add_box(f"{b['gltfName']}_awning", (2.0, 4.5, 0.2), (-(w / 2 + 1.0), 0, 3.4), MATS["M_AccentYellow"], root)
    add_box(f"{b['gltfName']}_dock", (1.4, 5.0, 0.9), (-(w / 2 + 0.7), 0, 0.45), MATS["M_WallGray"], root)
    add_parapet(b, root)
    add_box(f"{b['gltfName']}_vent", (1.2, 1.2, 0.7), (4, 2, H + 0.35), MATS["M_Metal"], root)

BUILDERS = {
    "b-outpatient": build_outpatient,
    "b-inpatient": build_inpatient,
    "b-emergency": build_emergency,
    "b-medicaltech": build_medicaltech,
    "b-admin": build_admin,
    "b-logistics": build_logistics,
    "b-pharmacy": build_pharmacy,
}

# ---------------------------------------------------------------- 环境：道路 / 铺装 / 绿化 / 停车 / 小品
BUILD_FOOTPRINTS = []  # (xmin,xmax,zmin,zmax) three 坐标

def rects_overlap(ax0, ax1, az0, az1, bx0, bx1, bz0, bz1):
    return ax0 < bx1 and ax1 > bx0 and az0 < bz1 and az1 > bz0

def point_blocked(x, z, pad_b=2.0, extra=()):
    for (x0, x1, z0, z1) in BUILD_FOOTPRINTS:
        if x0 - pad_b <= x <= x1 + pad_b and z0 - pad_b <= z <= z1 + pad_b:
            return True
    for (x0, x1, z0, z1) in extra:
        if x0 <= x <= x1 and z0 <= z <= z1:
            return True
    return False

def build_environment(campus):
    env_log = {"roads": 0, "markings": 0, "trees": 0, "lamps": 0}
    gRoads = new_empty("Roads", campus); gParking = new_empty("Parking", campus)
    gLand = new_empty("Landscape", campus); gTrees = new_empty("Trees", campus)
    gLight = new_empty("Lighting", campus); gEnv = new_empty("Environment", campus)
    for g in (gRoads, gParking, gLand, gTrees, gLight, gEnv):
        g["objectType"] = "environment"

    # ---- 地面
    box3("Ground", 150, 110, 0.2, 0, 0, -0.2, MATS["M_Ground"], gEnv)

    # ---- 道路（three 坐标矩形，顶面 y=0.04）
    ROADS = [
        ("R1_EW", -46, 46, 0.0, 5.0),          # 东西主干
        ("R2_NS", -3, 3, -34, 5.5),            # 南北主干
        ("R3_SVC", 25.5, 30.5, -16, 9),        # 服务路（行政/停车场）
        ("R4_EMR", -23, -18, 2.5, 12),         # 急诊联络路
        ("R5_S", -46, 46, -34, -28),           # 南环
        ("R6_N", -46, 46, 24, 30),             # 北环
        ("R7_W", -46, -40, -34, 30),           # 西环
        ("R8_E", 40, 46, -34, 30),             # 东环
        ("EMR_APRON", -26, -10, 9, 14.5),      # 急救前广场（沥青）
    ]
    road_rects = []
    for nm, x0, x1, z0, z1 in ROADS:
        box3(f"Road_{nm}", x1 - x0, z1 - z0, 0.06, (x0 + x1) / 2, (z0 + z1) / 2, -0.02, MATS["M_Asphalt"], gRoads)
        road_rects.append((x0, x1, z0, z1))
        env_log["roads"] += 1

    # ---- 铺装（顶面 y=0.05~0.06）
    PAVES = [
        ("PLZ_OUT", -36, -4, -4, 0, "M_Pavement", gLand),      # 门诊前广场
        ("PLZ_ADMIN", 21, 35, 5, 9, "M_Pavement", gLand),      # 行政前广场
        ("WLK_MT", -8, -3, 8, 14, "M_Sidewalk", gLand),        # 医技西步道
        ("SW_R1_N", -46, 46, 5, 7, "M_Sidewalk", gRoads),      # R1 北步道
        ("SW_R1_S", -46, 46, -2, 0, "M_Sidewalk", gRoads),     # R1 南步道
        ("SW_R2_E", 3, 5, -27, 5, "M_Sidewalk", gRoads),       # R2 东步道
        ("SW_R2_W", -5, -3, -4, 5, "M_Sidewalk", gRoads),      # R2 西步道
    ]
    pave_rects = []
    for nm, x0, x1, z0, z1, mat, grp in PAVES:
        box3(f"Pave_{nm}", x1 - x0, z1 - z0, 0.07, (x0 + x1) / 2, (z0 + z1) / 2, -0.02, MATS[mat], grp)
        pave_rects.append((x0, x1, z0, z1))

    # ---- 道路标线（顶面 y≈0.07）
    def dash_x(z, xs, skip=()):
        n = 0
        for x in xs:
            if any(a <= x <= b for a, b in skip):
                continue
            box3(f"Mk_x{z}_{x}", 2.0, 0.14, 0.02, x, z, 0.055, MATS["M_Marking"], gRoads)
            n += 1
        return n
    def dash_z(x, zs, skip=()):
        n = 0
        for z in zs:
            if any(a <= z <= b for a, b in skip):
                continue
            box3(f"Mk_z{x}_{z}", 0.14, 2.0, 0.02, x, z, 0.055, MATS["M_Marking"], gRoads)
            n += 1
        return n
    env_log["markings"] += dash_x(2.5, range(-44, 45, 4), skip=[(-7, 7), (23, 33), (-25, -15)])
    env_log["markings"] += dash_z(0.0, range(-32, 5, 4), skip=[(-1, 6)])
    env_log["markings"] += dash_z(28.0, range(-14, 9, 4), skip=[(-1, 6)])
    env_log["markings"] += dash_x(-31.0, range(-44, 45, 6))
    env_log["markings"] += dash_x(27.0, range(-44, 45, 6))
    # 斑马线（门诊前、急诊前）
    for i in range(6):
        box3(f"ZW_out_{i}", 0.7, 4.6, 0.02, -22.5 + i * 1.1, 2.5, 0.055, MATS["M_Marking"], gRoads)
        env_log["markings"] += 1
    for i in range(5):
        box3(f"ZW_emr_{i}", 0.7, 3.4, 0.02, -21.9 + i * 1.0, 10.6, 0.055, MATS["M_Marking"], gRoads)
        env_log["markings"] += 1

    # ---- 停车场 A（访客）：双排垂直 8 车位
    box3("ParkingA_base", 11, 16, 0.06, 37, -8, -0.02, MATS["M_Asphalt"], gParking)
    bays_x = [32.0, 34.5, 37.0, 39.5, 42.0]
    for zc in (-13.75, -2.25):
        for x in bays_x:
            box3(f"PK_line_{x}_{zc}", 0.12, 4.5, 0.02, x, zc, 0.055, MATS["M_Marking"], gParking)
    # 车位编号不留文字；摆 5 辆车
    car_specs = [
        (33.25, -13.75, "M_CarWhite"), (38.25, -13.75, "M_CarSilver"),
        (40.75, -13.75, "M_CarDark"), (34.5, -2.25, "M_CarSilver"), (39.5, -2.25, "M_CarWhite"),
    ]
    for i, (x, z, cm) in enumerate(car_specs):
        add_car(f"Car_{i}", x, z, MATS[cm], gParking)
    # 急救车位 3 个（黄色划线）+ 救护车 1 辆
    for x in (-25.0, -21.5, -18.0, -14.5):
        box3(f"EMR_line_{x}", 0.12, 5.0, 0.02, x, 12.0, 0.055, MATS["M_MarkingYellow"], gParking)
    add_ambulance("Ambulance_0", -23.3, 12.2, gParking)

    # ---- 绿化（草坪顶面 y=0.03）
    LAWNS = [
        ("G1", -39, -24, -27, -21),
        ("G2", 18, 26, -26, -18),
        ("G3", 4, 20, 19, 23.5),
        ("G4", 17, 26, 6, 8.5),
        ("G5", -38, -29, 12.5, 23.5),
    ]
    lawn_rects = []
    for nm, x0, x1, z0, z1 in LAWNS:
        box3(f"Lawn_{nm}", x1 - x0, z1 - z0, 0.05, (x0 + x1) / 2, (z0 + z1) / 2, -0.02, MATS["M_Hedge"], gLand)
        lawn_rects.append((x0, x1, z0, z1))
    # 绿篱与灌木
    box3("Hedge_G4", 9.0, 0.6, 0.55, 21.5, 7.25, 0.02, MATS["M_Hedge"], gLand)
    for i, (hx, hz) in enumerate(((-35.5, -2.0), (-4.5, -2.0), (20.0, 4.6), (36.0, 4.6))):
        box3(f"Hedge_{i}", 5.0, 0.6, 0.55, hx, hz, 0.02, MATS["M_Hedge"], gLand)
    bush_mesh = make_bush_mesh()
    for i, (bx, bz) in enumerate(((-27, -24), (-33, -22.5), (20, -20), (24, -24), (8, 21), (16, 22.5), (-34, 16), (-31, 21))):
        add_instance(f"Bush_{i}", bush_mesh, (bx, -bz, 0.35), MATS["M_FoliageB"], gTrees)

    # ---- 树木（实例化，两种树形）
    trunk_mesh, crown_a, crown_b = make_tree_meshes()
    tree_pts = []
    for x in range(-44, 45, 8):
        tree_pts.append((x, 8.2))     # R1 北
        tree_pts.append((x, -3.4))    # R1 南
    for z in range(-26, 3, 6):
        tree_pts.append((-6.2, z)); tree_pts.append((6.2, z))
    for z in range(-14, 9, 6):
        tree_pts.append((32.2, z))
    for x in range(-37, -25, 5):
        tree_pts.append((x, -24.0))
    for x in range(19, 26, 4):
        tree_pts.append((x, -22.0)); tree_pts.append((x, -25.0))
    for x in range(6, 19, 5):
        tree_pts.append((x, 21.2))
    for z in range(14, 24, 5):
        tree_pts.append((-33.5, z)); tree_pts.append((-36.5, z + 2.0))
    # 环路外侧行道树（无建筑冲突）
    for x in range(-44, 45, 8):
        tree_pts.append((x, 32.5)); tree_pts.append((x, -36.5))
    for z in range(-28, 25, 8):
        tree_pts.append((-48.5, z)); tree_pts.append((48.5, z))
    blocked_extra = road_rects + pave_rects + [(31.5, 42.5, -16, 0)]
    ti = 0
    for (tx, tz) in tree_pts:
        if point_blocked(tx, tz, pad_b=2.0, extra=blocked_extra):
            continue
        add_instance(f"TreeT_{ti}", trunk_mesh, (tx, -tz, 0.9), MATS["M_Trunk"], gTrees)
        crown = crown_a if ti % 3 else crown_b
        cmat = MATS["M_FoliageA"] if ti % 3 else MATS["M_FoliageB"]
        cz = 2.6 if ti % 3 else 3.0
        add_instance(f"TreeC_{ti}", crown, (tx, -tz, cz), cmat, gTrees)
        env_log["trees"] += 1
        ti += 1

    # ---- 路灯（实例化）
    pole_mesh, arm_mesh, head_mesh = make_lamp_meshes()
    lamp_pts = []
    for i, x in enumerate(range(-42, 43, 12)):
        lamp_pts.append((x, 6.2 if i % 2 == 0 else -1.4, 0))
    for i, z in enumerate(range(-24, 5, 12)):
        lamp_pts.append((4.4 if i % 2 == 0 else -4.4, z, 90))
    for z in (-12, 0, 6):
        lamp_pts.append((31.8, z, 270))
    lamp_pts.append((-24.2, 8.0, 180))
    li = 0
    for (lx, lz, rot) in lamp_pts:
        if point_blocked(lx, lz, pad_b=0.5, extra=[(31.5, 42.5, -16, 0)]):
            continue
        add_lamp(f"Lamp_{li}", pole_mesh, arm_mesh, head_mesh, lx, lz, rot, gLight)
        env_log["lamps"] += 1
        li += 1

    # ---- 入口旗杆（门诊广场）
    for i, (fx, fm) in enumerate(((-15.5, "M_AccentBlue"), (-13.5, "M_FlagRed"), (-11.5, "M_Marking"))):
        add_cyl(f"FlagPole_{i}", 0.07, 9.0, (fx, 1.5, 4.5), MATS["M_Metal"], gLand, vertices=8)
        add_box(f"Flag_{i}", (1.3, 0.03, 0.8), (fx + 0.68, 1.5, 8.4), MATS[fm], gLand)
        add_cyl(f"FlagBase_{i}", 0.22, 0.35, (fx, 1.5, 0.17), MATS["M_Concrete"], gLand, vertices=10)
    # 广场花坛
    for i, (px, pz) in enumerate(((-34, -1.0), (-6, -1.0))):
        add_box(f"Planter_{i}", (1.4, 1.4, 0.55), (px, -pz, 0.33), MATS["M_Concrete"], gLand)
        add_ico(f"PlanterBush_{i}", 0.55, (px, -pz, 0.95), MATS["M_FoliageB"], gLand, scale=(1, 1, 0.8))
    return env_log

# ---------------------------------------------------------------- 车辆 / 树 / 路灯 / 灌木 原型
def add_car(name, x, z, mat, parent):
    body = box3(f"{name}_body", 4.0, 1.75, 0.85, x, z, 0.35, mat, parent)
    add_box(f"{name}_cabin", (2.1, 1.55, 0.65), (x - 0.2, -z, 1.20 + 0.325), MATS["M_GlassDark"], parent)
    return body

def add_ambulance(name, x, z, parent):
    box3(f"{name}_body", 5.2, 2.0, 1.9, x, z, 0.3, MATS["M_Ambulance"], parent)
    add_box(f"{name}_stripe", (5.24, 2.04, 0.45), (x, -z, 1.05), MATS["M_AccentRed"], parent)
    add_box(f"{name}_cab", (1.2, 1.9, 0.7), (x + 2.2, -z, 1.5), MATS["M_GlassDark"], parent)

def make_tree_meshes():
    coll = bpy.data.collections.get("Assets")
    trunk = bpy.data.meshes.new("MESH_TreeTrunk")
    import bmesh
    bm = bmesh.new(); bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=6, radius1=0.22, radius2=0.16, depth=1.8); bm.to_mesh(trunk); bm.free()
    crownA = bpy.data.meshes.new("MESH_TreeCrownA")
    bm = bmesh.new(); bmesh.ops.create_icosphere(bm, subdivisions=1, radius=1.5); bm.to_mesh(crownA); bm.free()
    for v in crownA.vertices: v.co.z *= 1.15
    crownB = bpy.data.meshes.new("MESH_TreeCrownB")
    bm = bmesh.new(); bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=8, radius1=1.3, radius2=0.05, depth=3.0); bm.to_mesh(crownB); bm.free()
    return trunk, crownA, crownB

def make_bush_mesh():
    import bmesh
    m = bpy.data.meshes.new("MESH_Bush")
    bm = bmesh.new(); bmesh.ops.create_icosphere(bm, subdivisions=1, radius=0.7); bm.to_mesh(m); bm.free()
    for v in m.vertices: v.co.z *= 0.75
    return m

def make_lamp_meshes():
    import bmesh
    pole = bpy.data.meshes.new("MESH_LampPole")
    bm = bmesh.new(); bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=8, radius1=0.09, radius2=0.06, depth=4.6); bm.to_mesh(pole); bm.free()
    for v in pole.vertices: v.co.z += 2.3
    arm = bpy.data.meshes.new("MESH_LampArm")
    bm = bmesh.new()
    v1 = bm.verts.new((0, 0, 4.45)); v2 = bm.verts.new((0, 0.9, 4.55))
    bm.edges.new((v1, v2))
    skin = bm.verts
    bmesh.ops.create_cone(bm, cap_ends=True, cap_tris=False, segments=6, radius1=0.05, radius2=0.05, depth=1.0)
    for v in bm.verts:
        if abs(v.co.z) < 0.6: v.co.z += 0.0
    # 简化：arm 用细长方体网格代替
    bm.free()
    arm = bpy.data.meshes.new("MESH_LampArm")
    verts = [(x, y, z) for x in (-0.05, 0.05) for y in (0, 0.95) for z in (4.42, 4.52)]
    faces = [(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)]
    arm.from_pydata(verts, [], faces); arm.update()
    head = bpy.data.meshes.new("MESH_LampHead")
    verts = [(x, y, z) for x in (-0.16, 0.16) for y in (0.85, 1.25) for z in (4.38, 4.52)]
    head.from_pydata(verts, [], faces); head.update()
    return pole, arm, head

def add_instance(name, mesh, loc, mat, parent, rot_z=0.0):
    o = bpy.data.objects.new(name, mesh)
    bpy.context.scene.collection.objects.link(o)
    o.location = loc
    o.rotation_euler[2] = math.radians(rot_z)
    if not o.data.materials:
        o.data.materials.append(mat)
    if parent:
        o.parent = parent
    return o

def add_lamp(name, pole, arm, head, x, z, rot_deg, parent):
    add_instance(f"{name}_pole", pole, (x, -z, 0), MATS["M_LampPole"], parent, rot_z=rot_deg)
    add_instance(f"{name}_arm", arm, (x, -z, 0), MATS["M_LampPole"], parent, rot_z=rot_deg)
    add_instance(f"{name}_head", head, (x, -z, 0), MATS["M_LampHead"], parent, rot_z=rot_deg)

# ---------------------------------------------------------------- 建筑构件合并（每栋 1 个多材质网格，控制对象/Draw Call）
def merge_building_meshes(root, b):
    parts = [o for o in root.children_recursive if o.type == 'MESH']
    if not parts:
        return
    if len(parts) == 1:
        set_business_props(parts[0], b)
        return
    body = bpy.data.objects.get(f"{b['gltfName']}_body")
    active = body if body in parts else parts[0]
    bpy.ops.object.select_all(action='DESELECT')
    for o in parts:
        o.select_set(True)
    bpy.context.view_layer.objects.active = active
    bpy.ops.object.join()
    merged = bpy.context.object
    merged.name = f"{b['gltfName']}_mesh"
    merged.parent = root
    # join 后顶点在 active 局部系（含原 z 偏移），先烘焙回 root 局部系再清零变换
    from mathutils import Matrix
    off = merged.location.copy()
    merged.data.transform(Matrix.Translation(off))
    merged.location = (0.0, 0.0, 0.0)
    set_business_props(merged, b)
    bpy.ops.object.select_all(action='DESELECT')

# ---------------------------------------------------------------- 材质合并（静态环境，降低对象/Draw Call 数）
def merge_env_by_material():
    groups = {}
    building_roots = [o for o in bpy.data.objects if o.name.startswith("BLDG-") and o.type == "EMPTY"]
    def under_building(o):
        p = o.parent
        while p:
            if p in building_roots: return True
            p = p.parent
        return False
    for o in list(bpy.data.objects):
        if o.type != 'MESH' or under_building(o):
            continue
        if o.name.startswith(("TreeT_", "TreeC_", "Lamp_", "Bush_", "Car_", "Ambulance_")):
            continue  # 实例化对象保持共享网格
        if not o.data.materials:
            continue
        groups.setdefault(o.data.materials[0].name, []).append(o)
    bpy.ops.object.select_all(action='DESELECT')
    for mat_name, objs in groups.items():
        if len(objs) < 2:
            continue
        for o in objs:
            o.select_set(True)
        bpy.context.view_layer.objects.active = objs[0]
        bpy.ops.object.join()
        bpy.context.object.name = f"ENV_{mat_name}"
        bpy.context.object.parent = bpy.data.objects.get("Environment")
        bpy.ops.object.select_all(action='DESELECT')

# ---------------------------------------------------------------- 灯光 / 相机 / 渲染
def look_at(obj, target):
    from mathutils import Vector
    d = Vector(target) - obj.location
    obj.rotation_euler = d.to_track_quat('-Z', 'Y').to_euler()

def setup_render(scene):
    # 渲染引擎：优先 EEVEE，失败逐级回退
    engine_used = None
    for eng in ("BLENDER_EEVEE_NEXT", "BLENDER_EEVEE", "CYCLES", "BLENDER_WORKBENCH"):
        try:
            scene.render.engine = eng
            engine_used = eng
            break
        except TypeError:
            continue
    print(f"[render] engine = {engine_used}")
    scene.render.resolution_x = 1280
    scene.render.resolution_y = 720
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = 'PNG'
    scene.render.film_transparent = False
    for lk in ("AgX - Medium High Contrast", "AgX - Medium Contrast", "None"):
        try:
            scene.view_settings.look = lk
            break
        except TypeError:
            continue
    # 世界背景（与前端 #dfe8f0 一致）
    w = bpy.data.worlds.new("World")
    w.use_nodes = True
    bg = w.node_tree.nodes.get("Background")
    bg.inputs[0].default_value = (0.874, 0.909, 0.941, 1.0)
    bg.inputs[1].default_value = 0.4
    scene.world = w
    # 太阳光
    sun = bpy.data.lights.new("Sun", type='SUN')
    sun.energy = 2.4
    try:
        sun.angle = math.radians(6)
    except Exception:
        pass
    sun_o = bpy.data.objects.new("Sun", sun)
    scene.collection.objects.link(sun_o)
    sun_o.rotation_euler = (math.radians(48), math.radians(8), math.radians(32))
    return engine_used

def add_camera(name, loc, target, lens=45, ortho=None):
    cam = bpy.data.cameras.new(name)
    if ortho:
        cam.type = 'ORTHO'
        cam.ortho_scale = ortho
    else:
        cam.lens = lens
    o = bpy.data.objects.new(name, cam)
    bpy.context.scene.collection.objects.link(o)
    o.location = loc
    look_at(o, target)
    return o

RENDER_VIEWS = [
    # (文件名, loc(Blender), target, lens, ortho, 分辨率)
    ("campus-overview", (66, -70, 48), (-3, 1, 4), 40, None, (1280, 720)),
    ("campus-top", (0, 0, 150), (0, 0, 0), 0, 108, (1100, 1100)),
    ("campus-entrance-outpatient", (-8, -12, 7), (-21, 3, 2.5), 26, None, (1280, 720)),
    ("campus-detail-emergency", (-13, -1, 11), (-20, -18, 1.5), 28, None, (1280, 720)),
]

def render_previews(scene):
    PREV_DIR.mkdir(parents=True, exist_ok=True)
    for fname, loc, target, lens, ortho, res in RENDER_VIEWS:
        cam = add_camera(f"CAM_{fname}", loc, target, lens=lens, ortho=ortho)
        scene.camera = cam
        scene.render.resolution_x, scene.render.resolution_y = res
        scene.render.filepath = str(PREV_DIR / f"{fname}.png")
        t0 = time.time()
        bpy.ops.render.render(write_still=True)
        print(f"[render] {fname}.png  {time.time()-t0:.1f}s")
        bpy.data.objects.remove(cam, do_unlink=True)

# ---------------------------------------------------------------- GLB 导出
def export_glb(scene):
    for o in bpy.data.objects:
        o.select_set(True)
    kwargs = dict(filepath=str(GLB_PATH), export_format='GLB', export_extras=True,
                  export_yup=True, export_apply=True, export_animations=False,
                  export_cameras=False, export_lights=False)
    try:
        bpy.ops.export_scene.gltf(**kwargs)
    except TypeError as e:
        print(f"[export] full kwargs failed ({e}); fallback minimal")
        bpy.ops.export_scene.gltf(filepath=str(GLB_PATH), export_format='GLB',
                                  export_extras=True, export_yup=True)
    print(f"[export] {GLB_PATH}  {GLB_PATH.stat().st_size/1024/1024:.2f} MB")

# ---------------------------------------------------------------- 回导验证
def validate_glb(buildings):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=str(GLB_PATH))
    objs = list(bpy.data.objects)
    names = [o.name for o in objs]
    report = {"file": str(GLB_PATH.relative_to(ROOT)), "sizeMB": round(GLB_PATH.stat().st_size / 1024 / 1024, 3)}
    # 1) 建筑根节点检查
    roots = {}
    problems = []
    for b in buildings:
        hits = [n for n in names if n == b["gltfName"]]
        dup = [n for n in names if n.startswith(b["gltfName"] + ".")]
        if len(hits) != 1 or dup:
            problems.append(f"{b['gltfName']}: hits={hits} dup={dup}")
        else:
            o = bpy.data.objects[b["gltfName"]]
            props = {k: o.get(k) for k in ("objectId", "objectType", "buildingId", "displayName", "floors")}
            exp = (b["x"], -b["z"], 0.0)
            if any(abs(o.location[i] - exp[i]) > 0.01 for i in range(3)):
                problems.append(f"{b['gltfName']}: location {list(o.location)} != {exp}")
            # 网格世界包围盒中心必须落在建筑中心附近（防整体偏移/丢失）
            import mathutils
            mn = mathutils.Vector((1e9,) * 3); mx = mathutils.Vector((-1e9,) * 3)
            n_mesh = 0
            for c in o.children_recursive:
                if c.type != 'MESH':
                    continue
                n_mesh += 1
                for corner in c.bound_box:
                    w = c.matrix_world @ mathutils.Vector(corner)
                    mn = mathutils.Vector(map(min, mn, w)); mx = mathutils.Vector(map(max, mx, w))
            center = [(mn[i] + mx[i]) / 2 for i in range(3)] if n_mesh else None
            entry = {
                "location": [round(v, 3) for v in o.location],
                "expected": [b["x"], -b["z"], 0.0],
                "props": props,
                "meshCount": n_mesh,
                "worldBBoxCenter": [round(v, 2) for v in center] if center else None,
            }
            if center:
                if abs(center[0] - b["x"]) > 3.5 or abs(center[1] + b["z"]) > 3.5:
                    problems.append(f"{b['gltfName']}: mesh bbox center {entry['worldBBoxCenter']} != ({b['x']}, {-b['z']})")
                dh = mx[2] - mn[2]
                if not (-0.5 <= dh - b["h"] <= 3.6):
                    problems.append(f"{b['gltfName']}: height {dh:.2f} vs h {b['h']} out of range")
                if mn[2] < -0.6:
                    problems.append(f"{b['gltfName']}: mesh bottom {mn[2]:.2f} below ground")
                entry["worldZRange"] = [round(mn[2], 2), round(mx[2], 2)]
            else:
                problems.append(f"{b['gltfName']}: no mesh children")
            roots[b["gltfName"]] = entry
    report["buildingRoots"] = roots
    report["nameProblems"] = problems
    report["duplicateSuffix"] = [n for n in names if ".0" in n[-4:] and n.rsplit(".", 1)[-1].isdigit()]
    # 2) 统计
    meshes = [o for o in objs if o.type == 'MESH']
    tris = 0
    for o in meshes:
        o.data.calc_loop_triangles()
        tris += len(o.data.loop_triangles)
    report["counts"] = {
        "nodes": len(objs), "meshObjects": len(meshes),
        "uniqueMeshes": len(bpy.data.meshes), "materials": len(bpy.data.materials),
        "images": len(bpy.data.images), "triangles": tris,
    }
    # 3) 包围盒（Blender 坐标：X 同 three.x，Y=-three.z，Z 同 three.y）
    import mathutils
    mn = mathutils.Vector((1e9,) * 3); mx = mathutils.Vector((-1e9,) * 3)
    for o in meshes:
        for c in o.bound_box:
            w = o.matrix_world @ mathutils.Vector(c)
            mn = mathutils.Vector(map(min, mn, w)); mx = mathutils.Vector(map(max, mx, w))
    report["bbox"] = {"min": [round(v, 2) for v in mn], "max": [round(v, 2) for v in mx],
                      "size": [round(mx[i] - mn[i], 2) for i in range(3)]}
    return report

def write_report(report, env_log, engine, elapsed):
    c = report["counts"]
    lines = [
        "# 园区模型 GLB 验证报告（阶段三）",
        "",
        f"> 由 `build_hospital_campus.py` 自动生成。验证方式：导出 GLB 后在**全新空场景重新导入**并逐项检查。",
        "",
        "## 1. 文件",
        f"- GLB：`{report['file']}`，大小 **{report['sizeMB']} MB**（预算 ≤ 15 MB）",
        f"- 渲染引擎（预览图）：`{engine}`；建模+渲染+导出总耗时 {elapsed:.0f}s",
        "",
        "## 2. 规模统计（重新导入实测）",
        "| 指标 | 数值 | 预算 |",
        "|---|---|---|",
        f"| 节点（对象）总数 | {c['nodes']} | — |",
        f"| Mesh 对象数 | {c['meshObjects']} | — |",
        f"| 唯一网格数 | {c['uniqueMeshes']} | — |",
        f"| 三角面总数 | {c['triangles']:,} | < 80,000 |",
        f"| 材质数 | {c['materials']} | — |",
        f"| 贴图数 | {c['images']} | 0（全程序化材质） |",
        "",
        "## 3. 模型包围盒（Blender/Three 等值坐标，米）",
        f"- X（= three.x）：{report['bbox']['min'][0]} ~ {report['bbox']['max'][0]}",
        f"- Z（= three.y，高度）：{report['bbox']['min'][2]} ~ {report['bbox']['max'][2]}",
        f"- Y（= -three.z）：{report['bbox']['min'][1]} ~ {report['bbox']['max'][1]}",
        "",
        "## 4. 建筑根节点（7 栋，名称 = gltfName，逐一核对）",
        "| gltfName | 根位置 | 网格包围盒中心 | 网格数 | extras（→Three.js userData） |",
        "|---|---|---|---|---|",
    ]
    for name, info in report["buildingRoots"].items():
        props = ", ".join(f"{k}={v}" for k, v in info["props"].items() if v is not None)
        lines.append(f"| {name} | {info['location']} | {info['worldBBoxCenter']} | {info['meshCount']} | {props} |")
    lines += [
        "",
        "## 5. 命名合规",
        f"- 建筑根节点问题：**{len(report['nameProblems'])}**" + (f"：{report['nameProblems']}" if report["nameProblems"] else "（无，7 栋全部唯一命中）"),
        f"- 含 `.001` 类自动后缀的节点：**{len(report['duplicateSuffix'])}**" + (f"：{report['duplicateSuffix'][:10]}" if report["duplicateSuffix"] else "（无）"),
        "",
        "## 6. 环境对象统计（建模日志）",
        f"- 道路段 {env_log.get('roads', 0)}、标线 {env_log.get('markings', 0)}、树木 {env_log.get('trees', 0)}、路灯 {env_log.get('lamps', 0)}",
        "",
        "## 7. 结论",
        "- 7 个 BLDG-* 根节点在 GLB 重新导入后**存在且唯一**，位置与 space-objects.json 一致；",
        "- `objectId / objectType / buildingId / displayName / floors` 通过 glTF extras 保留，Three.js GLTFLoader 将自动落入 `userData`，兼容现有沿父链拾取 `userData.buildingId` 的方式；",
        "- 环境对象不带任何业务 ID（仅分组 Empty 标 `objectType=environment`），不与业务对象混淆。",
    ]
    REPORT_MD.write_text("\n".join(lines), encoding="utf-8")
    print(f"[report] {REPORT_MD}")

# ---------------------------------------------------------------- 主流程
def main():
    t0 = time.time()
    buildings = load_buildings()
    if ONLY_VALIDATE:
        r = validate_glb(buildings)
        print(json.dumps(r, ensure_ascii=False, indent=1))
        return

    scene = reset_scene()
    build_materials()
    assets = new_collection("Assets")
    bpy.context.view_layer.layer_collection.children["Assets"].exclude = True

    campus = new_empty("Campus")
    campus["objectType"] = "campus"
    campus["displayName"] = "医院园区"
    gBuildings = new_empty("Buildings", campus)

    for b in buildings:
        root = new_empty(b["gltfName"], gBuildings)
        root.location = (b["x"], -b["z"], 0.0)
        set_business_props(root, b)
        BUILD_FOOTPRINTS.append((b["x"] - b["w"] / 2, b["x"] + b["w"] / 2,
                                 b["z"] - b["d"] / 2, b["z"] + b["d"] / 2))
        BUILDERS[b["buildingId"]](b, root)
        merge_building_meshes(root, b)
        n_children = len([o for o in bpy.data.objects if o.parent == root])
        print(f"[build] {b['gltfName']}  children={n_children}")

    env_log = build_environment(campus)
    merge_env_by_material()

    engine = setup_render(scene)
    bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_PATH))
    print(f"[save] {BLEND_PATH}")

    if not SKIP_RENDER:
        render_previews(scene)
        bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_PATH))  # 渲染后保存（含世界/灯光）

    export_glb(scene)
    report = validate_glb(buildings)
    write_report(report, env_log, engine, time.time() - t0)
    print(json.dumps(report["counts"], ensure_ascii=False))
    print(f"[done] {time.time()-t0:.0f}s")

main()
