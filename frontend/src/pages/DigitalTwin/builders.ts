// 数字孪生三维模型构建器：房间（墙/门/窗/天花板）+ 家具 + 医疗设备
// 纯 Three.js 程序化建模，不依赖外部 GLB 资源
import * as THREE from 'three';
import type { RoomDef, RoomType } from './types';

// ============================================================
// 通用材质（可复用，减少内存占用）
// ============================================================
const MAT = {
  wall: new THREE.MeshStandardMaterial({ color: 0xd8dee3, roughness: 0.95, metalness: 0.0 }),
  wallDark: new THREE.MeshStandardMaterial({ color: 0xb9c2ca, roughness: 0.9 }),
  // 墙顶压顶：深色细条，俯视时勾出每个房间的轮廓（"剖切"效果的关键）
  wallCap: new THREE.MeshStandardMaterial({ color: 0x5d6875, roughness: 0.85 }),
  baseboard: new THREE.MeshStandardMaterial({ color: 0x9a9a9a, roughness: 0.6 }),
  doorFrame: new THREE.MeshStandardMaterial({ color: 0x8b5a2b, roughness: 0.7 }),
  doorPanel: new THREE.MeshStandardMaterial({ color: 0xa0703a, roughness: 0.6 }),
  windowFrame: new THREE.MeshStandardMaterial({ color: 0xb0b0b0, roughness: 0.4, metalness: 0.5 }),
  glass: new THREE.MeshStandardMaterial({
    color: 0x9fd0ff,
    roughness: 0.05,
    metalness: 0.1,
    transparent: true,
    opacity: 0.35,
  }),
  ceiling: new THREE.MeshStandardMaterial({
    color: 0xffffff,
    roughness: 0.95,
    transparent: true,
    opacity: 0.22,
    side: THREE.DoubleSide,
  }),
  lightPanel: new THREE.MeshStandardMaterial({
    color: 0xfff8e0,
    emissive: 0xfff4c0,
    emissiveIntensity: 1.2,
  }),
  // 床
  bedFrame: new THREE.MeshStandardMaterial({ color: 0x4a5568, roughness: 0.4, metalness: 0.6 }),
  mattress: new THREE.MeshStandardMaterial({ color: 0xf0f0f0, roughness: 0.9 }),
  pillow: new THREE.MeshStandardMaterial({ color: 0xffffff, roughness: 0.9 }),
  bedRail: new THREE.MeshStandardMaterial({ color: 0x718096, roughness: 0.3, metalness: 0.7 }),
  // 家具
  wood: new THREE.MeshStandardMaterial({ color: 0xc9a87a, roughness: 0.6 }),
  woodDark: new THREE.MeshStandardMaterial({ color: 0x8b6f47, roughness: 0.5 }),
  metal: new THREE.MeshStandardMaterial({ color: 0xa0aec0, roughness: 0.3, metalness: 0.7 }),
  metalDark: new THREE.MeshStandardMaterial({ color: 0x5a6573, roughness: 0.3, metalness: 0.6 }),
  fabric: new THREE.MeshStandardMaterial({ color: 0x6b8bb5, roughness: 0.9 }),
  fabricBlue: new THREE.MeshStandardMaterial({ color: 0x3b6fa0, roughness: 0.8 }),
  screen: new THREE.MeshStandardMaterial({ color: 0x1a1a2e, emissive: 0x0a3a5a, emissiveIntensity: 0.6 }),
  plastic: new THREE.MeshStandardMaterial({ color: 0xe8e8e8, roughness: 0.5 }),
  // 医疗设备
  ctShell: new THREE.MeshStandardMaterial({ color: 0xe8e8e8, roughness: 0.3, metalness: 0.3 }),
  ctBore: new THREE.MeshStandardMaterial({ color: 0x1a1a2e, roughness: 0.4, metalness: 0.5 }),
  mriShell: new THREE.MeshStandardMaterial({ color: 0xdde5ee, roughness: 0.4, metalness: 0.2 }),
  mriBore: new THREE.MeshStandardMaterial({ color: 0x2d5a3d, roughness: 0.6 }),
  tablePad: new THREE.MeshStandardMaterial({ color: 0xf5deb3, roughness: 0.8 }),
  // 监护仪
  monitorBody: new THREE.MeshStandardMaterial({ color: 0x1e293b, roughness: 0.4 }),
  ledGreen: new THREE.MeshStandardMaterial({ color: 0x22c55e, emissive: 0x22c55e, emissiveIntensity: 1.5 }),
  ledRed: new THREE.MeshStandardMaterial({ color: 0xef4444, emissive: 0xef4444, emissiveIntensity: 1.5 }),
  ledYellow: new THREE.MeshStandardMaterial({ color: 0xfacc15, emissive: 0xfacc15, emissiveIntensity: 1.5 }),
  // 实验室
  labTop: new THREE.MeshStandardMaterial({ color: 0xe2e8f0, roughness: 0.3 }),
  sink: new THREE.MeshStandardMaterial({ color: 0xc0c0c0, roughness: 0.2, metalness: 0.8 }),
  plant: new THREE.MeshStandardMaterial({ color: 0x4c9a52, roughness: 0.8 }),
};

// ============================================================
// 走廊矩形（用于自动判定每个房间门朝向哪面墙）
// ============================================================
interface Rect { cx: number; cz: number; hw: number; hd: number; }
const CORRIDORS: Rect[] = [
  { cx: -12, cz: -10, hw: 22, hd: 1.5 }, // 横向走廊 A
  { cx: -12, cz: 4, hw: 22, hd: 1.5 },   // 横向走廊 B
  { cx: -12, cz: 16, hw: 15, hd: 1.5 },  // 横向走廊 C
  { cx: 28, cz: 4, hw: 2, hd: 18 },      // 主走廊
  { cx: -22, cz: 18, hw: 9, hd: 1.5 },   // 急诊专用走廊
];

function distPointRect(px: number, pz: number, r: Rect): number {
  const dx = Math.max(Math.abs(px - r.cx) - r.hw, 0);
  const dz = Math.max(Math.abs(pz - r.cz) - r.hd, 0);
  return Math.sqrt(dx * dx + dz * dz);
}

type Side = 'north' | 'south' | 'east' | 'west';

/** 计算房间门应该开在哪面墙（朝向最近走廊） */
export function getDoorSide(room: RoomDef): Side {
  const mids: Record<Side, [number, number]> = {
    north: [room.x, room.z - room.d / 2],
    south: [room.x, room.z + room.d / 2],
    east: [room.x + room.w / 2, room.z],
    west: [room.x - room.w / 2, room.z],
  };
  let best: Side = 'south';
  let bestDist = Infinity;
  for (const side of Object.keys(mids) as Side[]) {
    const [px, pz] = mids[side];
    let d = Infinity;
    for (const c of CORRIDORS) d = Math.min(d, distPointRect(px, pz, c));
    if (d < bestDist) { bestDist = d; best = side; }
  }
  return best;
}

// ============================================================
// 房间三维模型：地板 + 四面墙 + 门 + 窗 + 天花板 + 灯具
// ============================================================
export function createRoom3D(
  room: RoomDef,
  floorColor: string,
  doorSide: Side,
  opts: { ceiling?: boolean } = { ceiling: false },
): THREE.Group {
  const g = new THREE.Group();
  const { w, d } = room;
  const h = 2.4; // 可视墙高（真实层高 3m，此处降低以便俯视时能看进房间内部）
  const wt = 0.12; // 墙厚

  // ---- 地板 ----
  const floorColorObj = new THREE.Color(floorColor);
  const floor = new THREE.Mesh(
    new THREE.BoxGeometry(w, 0.12, d),
    new THREE.MeshStandardMaterial({
      color: floorColorObj,
      roughness: 0.55,
      metalness: 0.0,
      // 加一点自发光，防止 ACES 色调映射把浅色系压成灰
      emissive: floorColorObj,
      emissiveIntensity: 0.3,
    }),
  );
  floor.position.y = 0.06;
  floor.receiveShadow = true;
  floor.userData = { kind: 'floor' };
  g.add(floor);

  // ---- 踢脚板（沿房间四周贴地） ----
  const bbH = 0.08;
  const bbMat = MAT.baseboard;
  const addBaseboard = (bw: number, bd: number, px: number, pz: number) => {
    const bb = new THREE.Mesh(new THREE.BoxGeometry(bw, bbH, bd), bbMat);
    bb.position.set(px, bbH / 2, pz);
    g.add(bb);
  };
  addBaseboard(w, 0.02, 0, -d / 2 + 0.01);
  addBaseboard(w, 0.02, 0, d / 2 - 0.01);
  addBaseboard(0.02, d, -w / 2 + 0.01, 0);
  addBaseboard(0.02, d, w / 2 - 0.01, 0);

  // ---- 墙（带门洞） ----
  const doorW = 1.0;
  const doorH = 2.1;

  // 沿 x 方向的墙（南北墙），宽 w
  const buildWallX = (zPos: number, isDoorSide: boolean) => {
    if (isDoorSide) {
      const leftW = (w - doorW) / 2;
      const rightW = leftW;
      const lintelY = doorH + (h - doorH) / 2;
      // 左墙段
      const lw = new THREE.Mesh(new THREE.BoxGeometry(leftW, h, wt), MAT.wall);
      lw.position.set(-w / 2 + leftW / 2, h / 2, zPos);
      lw.castShadow = true; lw.receiveShadow = true; g.add(lw);
      // 右墙段
      const rw = new THREE.Mesh(new THREE.BoxGeometry(rightW, h, wt), MAT.wall);
      rw.position.set(w / 2 - rightW / 2, h / 2, zPos);
      rw.castShadow = true; rw.receiveShadow = true; g.add(rw);
      // 门楣
      const lint = new THREE.Mesh(new THREE.BoxGeometry(doorW, h - doorH, wt), MAT.wall);
      lint.position.set(0, lintelY, zPos);
      g.add(lint);
      // 门框
      const jambMat = MAT.doorFrame;
      const lj = new THREE.Mesh(new THREE.BoxGeometry(0.06, doorH, wt + 0.02), jambMat);
      lj.position.set(-doorW / 2, doorH / 2, zPos); g.add(lj);
      const rj = new THREE.Mesh(new THREE.BoxGeometry(0.06, doorH, wt + 0.02), jambMat);
      rj.position.set(doorW / 2, doorH / 2, zPos); g.add(rj);
      const head = new THREE.Mesh(new THREE.BoxGeometry(doorW, 0.06, wt + 0.02), jambMat);
      head.position.set(0, doorH, zPos); g.add(head);
      // 门板（半开，向内）
      const door = new THREE.Mesh(new THREE.BoxGeometry(doorW - 0.04, doorH - 0.05, 0.04), MAT.doorPanel);
      door.position.set(-doorW / 2 + 0.04, (doorH - 0.05) / 2, zPos + (zPos < 0 ? 0.04 : -0.04));
      door.rotation.y = zPos < 0 ? -Math.PI / 6 : Math.PI / 6;
      g.add(door);
    } else {
      const wall = new THREE.Mesh(new THREE.BoxGeometry(w, h, wt), MAT.wall);
      wall.position.set(0, h / 2, zPos);
      wall.castShadow = true; wall.receiveShadow = true; g.add(wall);
    }
  };

  // 沿 z 方向的墙（东西墙），深 d
  const buildWallZ = (xPos: number, isDoorSide: boolean) => {
    if (isDoorSide) {
      const leftD = (d - doorW) / 2;
      const lintelY = doorH + (h - doorH) / 2;
      const lw = new THREE.Mesh(new THREE.BoxGeometry(wt, h, leftD), MAT.wall);
      lw.position.set(xPos, h / 2, -d / 2 + leftD / 2);
      lw.castShadow = true; lw.receiveShadow = true; g.add(lw);
      const rw = new THREE.Mesh(new THREE.BoxGeometry(wt, h, leftD), MAT.wall);
      rw.position.set(xPos, h / 2, d / 2 - leftD / 2);
      rw.castShadow = true; rw.receiveShadow = true; g.add(rw);
      const lint = new THREE.Mesh(new THREE.BoxGeometry(wt, h - doorH, doorW), MAT.wall);
      lint.position.set(xPos, lintelY, 0); g.add(lint);
      const jambMat = MAT.doorFrame;
      const lj = new THREE.Mesh(new THREE.BoxGeometry(wt + 0.02, doorH, 0.06), jambMat);
      lj.position.set(xPos, doorH / 2, -doorW / 2); g.add(lj);
      const rj = new THREE.Mesh(new THREE.BoxGeometry(wt + 0.02, doorH, 0.06), jambMat);
      rj.position.set(xPos, doorH / 2, doorW / 2); g.add(rj);
      const head = new THREE.Mesh(new THREE.BoxGeometry(wt + 0.02, 0.06, doorW), jambMat);
      head.position.set(xPos, doorH, 0); g.add(head);
      const door = new THREE.Mesh(new THREE.BoxGeometry(0.04, doorH - 0.05, doorW - 0.04), MAT.doorPanel);
      door.position.set(xPos + (xPos < 0 ? 0.04 : -0.04), (doorH - 0.05) / 2, -doorW / 2 + 0.04);
      door.rotation.y = xPos < 0 ? Math.PI / 6 : -Math.PI / 6;
      g.add(door);
    } else {
      const wall = new THREE.Mesh(new THREE.BoxGeometry(wt, h, d), MAT.wall);
      wall.position.set(xPos, h / 2, 0);
      wall.castShadow = true; wall.receiveShadow = true; g.add(wall);
    }
  };

  buildWallX(-d / 2, doorSide === 'north');
  buildWallX(d / 2, doorSide === 'south');
  buildWallZ(-w / 2, doorSide === 'west');
  buildWallZ(w / 2, doorSide === 'east');

  // ---- 墙顶压顶（深色细条）：俯视时把每个房间的边界勾出来 ----
  const capH = 0.05;
  const capY = h - capH / 2;
  const capT = wt * 1.6;
  [
    new THREE.BoxGeometry(w + wt, capH, capT), // 北/南
    new THREE.BoxGeometry(w + wt, capH, capT),
    new THREE.BoxGeometry(capT, capH, d + wt), // 东/西
    new THREE.BoxGeometry(capT, capH, d + wt),
  ].forEach((geo, i) => {
    const cap = new THREE.Mesh(geo, MAT.wallCap);
    if (i === 0) cap.position.set(0, capY, -d / 2);
    if (i === 1) cap.position.set(0, capY, d / 2);
    if (i === 2) cap.position.set(-w / 2, capY, 0);
    if (i === 3) cap.position.set(w / 2, capY, 0);
    g.add(cap);
  });

  // ---- 窗户（放在与门垂直的两面墙上，各 1-2 扇） ----
  if (room.type !== 'corridor' && w > 3 && d > 3) {
    const winW = Math.min(1.4, w * 0.3);
    const winH = 1.1;
    const winY = 1.3;
    const perpSides: Side[] =
      doorSide === 'north' || doorSide === 'south' ? ['east', 'west'] : ['north', 'south'];

    perpSides.forEach((side) => {
      const isXWall = side === 'north' || side === 'south';
      const wallLen = isXWall ? w : d;
      if (wallLen < winW + 0.6) return;
      const offset = wallLen * 0.25;
      [-1, 1].forEach((sign) => {
        const cx = isXWall ? sign * offset : (side === 'east' ? w / 2 : -w / 2);
        const cz = isXWall ? (side === 'south' ? d / 2 : -d / 2) : sign * offset;
        // 窗框
        const frameGeo = isXWall
          ? new THREE.BoxGeometry(winW, winH, 0.06)
          : new THREE.BoxGeometry(0.06, winH, winW);
        const frame = new THREE.Mesh(frameGeo, MAT.windowFrame);
        frame.position.set(cx, winY, cz);
        g.add(frame);
        // 玻璃
        const glassGeo = isXWall
          ? new THREE.BoxGeometry(winW - 0.12, winH - 0.12, 0.02)
          : new THREE.BoxGeometry(0.02, winH - 0.12, winW - 0.12);
        const glass = new THREE.Mesh(glassGeo, MAT.glass);
        glass.position.set(cx, winY, cz);
        g.add(glass);
        // 窗中梃
        const mullionGeo = isXWall
          ? new THREE.BoxGeometry(0.03, winH - 0.12, 0.06)
          : new THREE.BoxGeometry(0.06, winH - 0.12, 0.03);
        const mullion = new THREE.Mesh(mullionGeo, MAT.windowFrame);
        mullion.position.set(cx, winY, cz);
        g.add(mullion);
      });
    });
  }

  // ---- 天花板（默认隐藏，否则从上方俯视会变成一格格白色盒盖） ----
  if (opts.ceiling) {
    const ceiling = new THREE.Mesh(new THREE.BoxGeometry(w, 0.05, d), MAT.ceiling);
    ceiling.position.y = h;
    g.add(ceiling);
    const panelCount = Math.max(1, Math.min(3, Math.floor(Math.min(w, d) / 3)));
    for (let i = 0; i < panelCount; i++) {
      const px = (i - (panelCount - 1) / 2) * Math.min(w, d) * 0.3;
      const panel = new THREE.Mesh(
        new THREE.BoxGeometry(Math.min(1.2, w * 0.25), 0.02, Math.min(0.4, d * 0.15)),
        MAT.lightPanel,
      );
      panel.position.set(px, h - 0.02, 0);
      g.add(panel);
    }
  }

  return g;
}

// ============================================================
// 床位模型：床架 + 床垫 + 枕头 + 护栏 + 状态指示灯
// ============================================================
export function createBed3D(statusColor: string): THREE.Group {
  const g = new THREE.Group();
  // 床架
  const frame = new THREE.Mesh(new THREE.BoxGeometry(1.0, 0.3, 2.1), MAT.bedFrame);
  frame.position.y = 0.15;
  frame.castShadow = true;
  g.add(frame);
  // 床垫
  const mat = new THREE.Mesh(new THREE.BoxGeometry(0.92, 0.16, 2.0), MAT.mattress);
  mat.position.y = 0.38;
  g.add(mat);
  // 枕头
  const pillow = new THREE.Mesh(new THREE.BoxGeometry(0.55, 0.08, 0.32), MAT.pillow);
  pillow.position.set(0, 0.5, -0.78);
  g.add(pillow);
  // 床头板
  const head = new THREE.Mesh(new THREE.BoxGeometry(1.0, 0.55, 0.06), MAT.bedFrame);
  head.position.set(0, 0.55, -1.02);
  g.add(head);
  // 床尾板
  const foot = new THREE.Mesh(new THREE.BoxGeometry(1.0, 0.35, 0.06), MAT.bedFrame);
  foot.position.set(0, 0.35, 1.02);
  g.add(foot);
  // 护栏（两侧，可升降）
  [-0.48, 0.48].forEach((x) => {
    const rail = new THREE.Mesh(new THREE.BoxGeometry(0.03, 0.25, 1.6), MAT.bedRail);
    rail.position.set(x, 0.6, 0);
    g.add(rail);
  });
  // 床腿（四角）
  [[-0.42, -0.92], [0.42, -0.92], [-0.42, 0.92], [0.42, 0.92]].forEach(([x, z]) => {
    const leg = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.15, 0.06), MAT.bedFrame);
    leg.position.set(x, 0.075, z);
    g.add(leg);
  });
  // 状态指示灯（床头上方，用床位状态颜色）
  const led = new THREE.Mesh(
    new THREE.SphereGeometry(0.05, 8, 8),
    new THREE.MeshStandardMaterial({
      color: new THREE.Color(statusColor),
      emissive: new THREE.Color(statusColor),
      emissiveIntensity: 1.5,
    }),
  );
  led.position.set(0, 0.85, -0.95);
  g.add(led);
  return g;
}

// ============================================================
// 床头柜
// ============================================================
export function createBedsideTable(): THREE.Group {
  const g = new THREE.Group();
  const body = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.5, 0.4), MAT.wood);
  body.position.y = 0.25;
  body.castShadow = true;
  g.add(body);
  // 抽屉线
  const line = new THREE.Mesh(new THREE.BoxGeometry(0.4, 0.02, 0.01), MAT.woodDark);
  line.position.set(0, 0.25, 0.205);
  g.add(line);
  const knob = new THREE.Mesh(new THREE.SphereGeometry(0.02, 6, 6), MAT.metal);
  knob.position.set(0, 0.25, 0.21);
  g.add(knob);
  return g;
}

// ============================================================
// 输液架
// ============================================================
export function createInfusionStand(): THREE.Group {
  const g = new THREE.Group();
  const base = new THREE.Mesh(new THREE.CylinderGeometry(0.18, 0.22, 0.06, 12), MAT.metalDark);
  base.position.y = 0.03;
  g.add(base);
  const pole = new THREE.Mesh(new THREE.CylinderGeometry(0.02, 0.02, 2.0, 8), MAT.metal);
  pole.position.y = 1.03;
  g.add(pole);
  // 挂钩
  const hook = new THREE.Mesh(new THREE.CylinderGeometry(0.01, 0.01, 0.15, 6), MAT.metal);
  hook.position.set(0.06, 1.95, 0);
  hook.rotation.z = Math.PI / 2;
  g.add(hook);
  // 输液袋
  const bag = new THREE.Mesh(new THREE.BoxGeometry(0.12, 0.2, 0.04), MAT.glass);
  bag.position.set(0.06, 1.8, 0);
  g.add(bag);
  return g;
}

// ============================================================
// 监护仪（带屏幕 + LED）
// ============================================================
export function createPatientMonitor(): THREE.Group {
  const g = new THREE.Group();
  // 立柱
  const pole = new THREE.Mesh(new THREE.CylinderGeometry(0.025, 0.025, 1.2, 8), MAT.metalDark);
  pole.position.y = 0.6;
  g.add(pole);
  // 底座
  const base = new THREE.Mesh(new THREE.BoxGeometry(0.3, 0.05, 0.3), MAT.metalDark);
  base.position.y = 0.025;
  g.add(base);
  // 机身
  const body = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.22, 0.08), MAT.monitorBody);
  body.position.y = 1.25;
  g.add(body);
  // 屏幕
  const screen = new THREE.Mesh(new THREE.BoxGeometry(0.26, 0.16, 0.02), MAT.screen);
  screen.position.set(0, 1.25, 0.045);
  g.add(screen);
  // LED 指示灯（绿/黄/红）
  const ledColors = [MAT.ledGreen, MAT.ledYellow, MAT.ledRed];
  ledColors.forEach((m, i) => {
    const led = new THREE.Mesh(new THREE.SphereGeometry(0.015, 6, 6), m);
    led.position.set(-0.1 + i * 0.1, 1.38, 0.045);
    g.add(led);
  });
  return g;
}

// ============================================================
// CT 扫描仪
// ============================================================
export function createCTScanner(): THREE.Group {
  const g = new THREE.Group();
  // 扫描架外壳
  const shell = new THREE.Mesh(new THREE.CylinderGeometry(1.4, 1.4, 0.8, 32), MAT.ctShell);
  shell.rotation.z = Math.PI / 2;
  shell.position.set(0, 1.0, 0);
  shell.castShadow = true;
  g.add(shell);
  // 扫描孔
  const bore = new THREE.Mesh(new THREE.CylinderGeometry(0.7, 0.7, 0.85, 32), MAT.ctBore);
  bore.rotation.z = Math.PI / 2;
  bore.position.set(0, 1.0, 0);
  g.add(bore);
  // 扫描架底座
  const stand = new THREE.Mesh(new THREE.BoxGeometry(1.4, 0.4, 0.8), MAT.metalDark);
  stand.position.set(0, 0.2, 0);
  g.add(stand);
  // 患者检查床
  const tableBase = new THREE.Mesh(new THREE.BoxGeometry(0.6, 0.15, 2.6), MAT.metal);
  tableBase.position.set(0, 0.55, 0.4);
  g.add(tableBase);
  const tablePad = new THREE.Mesh(new THREE.BoxGeometry(0.55, 0.06, 2.5), MAT.tablePad);
  tablePad.position.set(0, 0.65, 0.4);
  g.add(tablePad);
  // 床支柱
  const pillar = new THREE.Mesh(new THREE.BoxGeometry(0.3, 0.5, 0.3), MAT.metalDark);
  pillar.position.set(0, 0.25, 1.4);
  g.add(pillar);
  return g;
}

// ============================================================
// MRI 扫描仪
// ============================================================
export function createMRIMachine(): THREE.Group {
  const g = new THREE.Group();
  // 磁体外壳（更大、更短粗）
  const shell = new THREE.Mesh(new THREE.CylinderGeometry(1.5, 1.5, 1.8, 32), MAT.mriShell);
  shell.rotation.z = Math.PI / 2;
  shell.position.set(0, 1.1, 0);
  shell.castShadow = true;
  g.add(shell);
  // 内腔（射频屏蔽，铜绿色）
  const bore = new THREE.Mesh(new THREE.CylinderGeometry(0.65, 0.65, 1.85, 32), MAT.mriBore);
  bore.rotation.z = Math.PI / 2;
  bore.position.set(0, 1.1, 0);
  g.add(bore);
  // 端盖装饰环
  [-0.9, 0.9].forEach((z) => {
    const ring = new THREE.Mesh(new THREE.TorusGeometry(1.4, 0.08, 8, 32), MAT.metalDark);
    ring.position.set(0, 1.1, z);
    g.add(ring);
  });
  // 检查床
  const tableBase = new THREE.Mesh(new THREE.BoxGeometry(0.6, 0.15, 2.8), MAT.metal);
  tableBase.position.set(0, 0.55, 0.6);
  g.add(tableBase);
  const tablePad = new THREE.Mesh(new THREE.BoxGeometry(0.55, 0.06, 2.7), MAT.tablePad);
  tablePad.position.set(0, 0.65, 0.6);
  g.add(tablePad);
  const pillar = new THREE.Mesh(new THREE.BoxGeometry(0.3, 0.5, 0.3), MAT.metalDark);
  pillar.position.set(0, 0.25, 1.8);
  g.add(pillar);
  return g;
}

// ============================================================
// DR（X 光机）：壁挂球管 + 摄片床 + 胸片架
// ============================================================
export function createDRScanner(): THREE.Group {
  const g = new THREE.Group();
  // 检查床
  const table = new THREE.Mesh(new THREE.BoxGeometry(0.8, 0.6, 2.2), MAT.metal);
  table.position.set(0, 0.3, 0);
  table.castShadow = true;
  g.add(table);
  const tableTop = new THREE.Mesh(new THREE.BoxGeometry(0.75, 0.05, 2.1), MAT.plastic);
  tableTop.position.set(0, 0.625, 0);
  g.add(tableTop);
  // X 光球管立柱（落地式）
  const col = new THREE.Mesh(new THREE.BoxGeometry(0.15, 2.4, 0.15), MAT.metalDark);
  col.position.set(-1.0, 1.2, 0);
  g.add(col);
  // 横臂
  const arm = new THREE.Mesh(new THREE.BoxGeometry(1.0, 0.1, 0.1), MAT.metalDark);
  arm.position.set(-0.5, 1.9, 0);
  g.add(arm);
  // 球管
  const tube = new THREE.Mesh(new THREE.BoxGeometry(0.35, 0.3, 0.4), MAT.monitorBody);
  tube.position.set(0, 1.9, 0);
  g.add(tube);
  // 胸片架（对侧墙）
  const bucky = new THREE.Mesh(new THREE.BoxGeometry(0.1, 1.8, 0.6), MAT.metalDark);
  bucky.position.set(1.2, 0.9, 0);
  g.add(bucky);
  return g;
}

// ============================================================
// 护士站：L 形柜台 + 双屏 + 座椅
// ============================================================
export function createNurseStation(w: number, d: number): THREE.Group {
  const g = new THREE.Group();
  const cw = Math.min(w - 0.6, 3.2);
  const cd = Math.min(d - 0.6, 1.2);
  // 柜台主体
  const counter = new THREE.Mesh(new THREE.BoxGeometry(cw, 1.1, cd), MAT.wood);
  counter.position.set(0, 0.55, 0);
  counter.castShadow = true;
  g.add(counter);
  // 台面
  const top = new THREE.Mesh(new THREE.BoxGeometry(cw + 0.1, 0.06, cd + 0.1), MAT.metal);
  top.position.set(0, 1.13, 0);
  g.add(top);
  // 前挡板（半高玻璃隔断）
  const glass = new THREE.Mesh(new THREE.BoxGeometry(cw, 0.5, 0.04), MAT.glass);
  glass.position.set(0, 1.38, cd / 2);
  g.add(glass);
  // 显示器 ×2
  [-0.6, 0.6].forEach((x) => {
    const mon = new THREE.Mesh(new THREE.BoxGeometry(0.55, 0.35, 0.04), MAT.monitorBody);
    mon.position.set(x, 1.45, -0.1);
    g.add(mon);
    const scr = new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.3, 0.02), MAT.screen);
    scr.position.set(x, 1.45, -0.07);
    g.add(scr);
    const stand = new THREE.Mesh(new THREE.BoxGeometry(0.04, 0.2, 0.04), MAT.metalDark);
    stand.position.set(x, 1.2, -0.1);
    g.add(stand);
  });
  // 座椅（柜台后方）
  const seat = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.08, 0.45), MAT.fabricBlue);
  seat.position.set(0, 0.55, -cd / 2 - 0.1);
  g.add(seat);
  const back = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.5, 0.06), MAT.fabricBlue);
  back.position.set(0, 0.8, -cd / 2 - 0.32);
  g.add(back);
  return g;
}

// ============================================================
// 诊室：诊查床 + 医生桌椅 + 病人椅 + 无影灯 + 药柜
// ============================================================
export function createClinicRoom(w: number, d: number): THREE.Group {
  const g = new THREE.Group();
  // 诊查床（靠墙）
  const bed = new THREE.Mesh(new THREE.BoxGeometry(0.75, 0.55, 1.9), MAT.metal);
  bed.position.set(-w / 2 + 0.6, 0.275, -d / 2 + 1.1);
  bed.castShadow = true;
  g.add(bed);
  const bedPad = new THREE.Mesh(new THREE.BoxGeometry(0.7, 0.06, 1.85), MAT.fabric);
  bedPad.position.set(-w / 2 + 0.6, 0.58, -d / 2 + 1.1);
  g.add(bedPad);
  // 医生桌
  const desk = new THREE.Mesh(new THREE.BoxGeometry(1.2, 0.08, 0.6), MAT.wood);
  desk.position.set(0.5, 0.75, 0.6);
  g.add(desk);
  // 桌腿
  [[-0.5, 0.3], [0.5, 0.3], [-0.5, -0.3], [0.5, -0.3]].forEach(([dx, dz]) => {
    const leg = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.75, 0.06), MAT.woodDark);
    leg.position.set(0.5 + dx, 0.375, 0.6 + dz);
    g.add(leg);
  });
  // 医生椅
  const dseat = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.08, 0.45), MAT.fabricBlue);
  dseat.position.set(0.5, 0.5, 1.1);
  g.add(dseat);
  const dback = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.5, 0.06), MAT.fabricBlue);
  dback.position.set(0.5, 0.78, 1.32);
  g.add(dback);
  // 病人椅
  const pseat = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.08, 0.45), MAT.fabric);
  pseat.position.set(-0.3, 0.5, 1.1);
  g.add(pseat);
  const pback = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.5, 0.06), MAT.fabric);
  pback.position.set(-0.3, 0.78, 1.32);
  g.add(pback);
  // 药柜
  const cab = new THREE.Mesh(new THREE.BoxGeometry(0.8, 1.8, 0.4), MAT.wood);
  cab.position.set(w / 2 - 0.5, 0.9, -d / 2 + 0.3);
  g.add(cab);
  // 无影灯
  const lampArm = new THREE.Mesh(new THREE.CylinderGeometry(0.02, 0.02, 1.0, 6), MAT.metal);
  lampArm.position.set(0, 2.3, -d / 2 + 1.1);
  lampArm.rotation.x = Math.PI / 2;
  g.add(lampArm);
  const lampHead = new THREE.Mesh(new THREE.CylinderGeometry(0.2, 0.15, 0.1, 16), MAT.metal);
  lampHead.position.set(0, 1.8, -d / 2 + 1.1);
  g.add(lampHead);
  const lampLight = new THREE.Mesh(
    new THREE.CircleGeometry(0.18, 16),
    new THREE.MeshStandardMaterial({ color: 0xfff8e0, emissive: 0xfff4c0, emissiveIntensity: 1.5, side: THREE.DoubleSide }),
  );
  lampLight.position.set(0, 1.75, -d / 2 + 1.1);
  lampLight.rotation.x = Math.PI / 2;
  g.add(lampLight);
  return g;
}

// ============================================================
// 实验室：中央实验台 + 墙边台 + 凳子
// ============================================================
export function createLabRoom(w: number, d: number): THREE.Group {
  const g = new THREE.Group();
  // 中央实验台
  const mid = new THREE.Mesh(new THREE.BoxGeometry(Math.min(w - 1, 2.5), 0.85, Math.min(d - 1, 1.2)), MAT.wood);
  mid.position.set(0, 0.425, 0);
  mid.castShadow = true;
  g.add(mid);
  const midTop = new THREE.Mesh(new THREE.BoxGeometry(Math.min(w - 1, 2.5) + 0.05, 0.05, Math.min(d - 1, 1.2) + 0.05), MAT.labTop);
  midTop.position.set(0, 0.875, 0);
  g.add(midTop);
  // 水槽
  const sink = new THREE.Mesh(new THREE.BoxGeometry(0.4, 0.08, 0.3), MAT.sink);
  sink.position.set(0, 0.9, 0);
  g.add(sink);
  // 墙边台（沿门对侧墙）
  const sideLen = Math.min(w - 0.5, 3);
  const side = new THREE.Mesh(new THREE.BoxGeometry(sideLen, 0.8, 0.5), MAT.wood);
  side.position.set(0, 0.4, -d / 2 + 0.35);
  g.add(side);
  const sideTop = new THREE.Mesh(new THREE.BoxGeometry(sideLen + 0.05, 0.04, 0.55), MAT.labTop);
  sideTop.position.set(0, 0.82, -d / 2 + 0.35);
  g.add(sideTop);
  // 凳子 ×2
  [-0.8, 0.8].forEach((x) => {
    const stool = new THREE.Mesh(new THREE.CylinderGeometry(0.16, 0.16, 0.06, 12), MAT.metalDark);
    stool.position.set(x, 0.5, 0);
    g.add(stool);
    const sleg = new THREE.Mesh(new THREE.CylinderGeometry(0.03, 0.03, 0.5, 6), MAT.metal);
    sleg.position.set(x, 0.22, 0);
    g.add(sleg);
  });
  return g;
}

// ============================================================
// 输液区：输液椅 ×N + 配药台
// ============================================================
export function createInfusionArea(w: number, d: number): THREE.Group {
  const g = new THREE.Group();
  const cols = Math.min(4, Math.floor(w / 2));
  const rows = Math.min(3, Math.floor(d / 1.8));
  for (let r = 0; r < rows; r++) {
    for (let c = 0; c < cols; c++) {
      const x = -w / 2 + 1.2 + c * 2;
      const z = -d / 2 + 1.0 + r * 1.8;
      // 座椅（可躺）
      const seat = new THREE.Mesh(new THREE.BoxGeometry(0.6, 0.1, 0.7), MAT.fabric);
      seat.position.set(x, 0.45, z);
      g.add(seat);
      const back = new THREE.Mesh(new THREE.BoxGeometry(0.6, 0.7, 0.1), MAT.fabric);
      back.position.set(x, 0.8, z - 0.3);
      back.rotation.x = -0.3;
      g.add(back);
      const sleg = new THREE.Mesh(new THREE.BoxGeometry(0.55, 0.4, 0.6), MAT.metalDark);
      sleg.position.set(x, 0.2, z);
      g.add(sleg);
      // 输液架
      const stand = createInfusionStand();
      stand.position.set(x + 0.45, 0, z);
      g.add(stand);
    }
  }
  return g;
}

// ============================================================
// 药房：柜台 + 药架
// ============================================================
export function createPharmacy(w: number, d: number): THREE.Group {
  const g = new THREE.Group();
  // 柜台
  const counter = new THREE.Mesh(new THREE.BoxGeometry(w - 0.4, 1.0, 0.6), MAT.wood);
  counter.position.set(0, 0.5, d / 2 - 0.6);
  g.add(counter);
  const top = new THREE.Mesh(new THREE.BoxGeometry(w - 0.3, 0.05, 0.65), MAT.metal);
  top.position.set(0, 1.02, d / 2 - 0.6);
  g.add(top);
  // 药架（沿对侧墙，多层）
  const shelfW = w - 0.6;
  for (let layer = 0; layer < 5; layer++) {
    const shelf = new THREE.Mesh(new THREE.BoxGeometry(shelfW, 0.04, 0.5), MAT.woodDark);
    shelf.position.set(0, 0.4 + layer * 0.35, -d / 2 + 0.4);
    g.add(shelf);
  }
  // 药品盒（随机色块）
  const colors = [0xff6b6b, 0x4ecdc4, 0xffe66d, 0xa8e6cf, 0xff8b94];
  for (let i = 0; i < 12; i++) {
    const box = new THREE.Mesh(
      new THREE.BoxGeometry(0.15, 0.12, 0.1),
      new THREE.MeshStandardMaterial({ color: colors[i % colors.length] }),
    );
    box.position.set(-shelfW / 2 + 0.2 + (i % 6) * 0.4, 0.46 + Math.floor(i / 6) * 0.35, -d / 2 + 0.4);
    g.add(box);
  }
  return g;
}

// ============================================================
// 大厅：服务台 + 等候椅 + 自助机
// ============================================================
export function createLobby(w: number, d: number): THREE.Group {
  const g = new THREE.Group();
  // 服务台
  const desk = new THREE.Mesh(new THREE.BoxGeometry(Math.min(w - 1, 5), 1.1, 0.8), MAT.wood);
  desk.position.set(0, 0.55, -d / 2 + 1.5);
  g.add(desk);
  const deskTop = new THREE.Mesh(new THREE.BoxGeometry(Math.min(w - 1, 5) + 0.1, 0.06, 0.85), MAT.metal);
  deskTop.position.set(0, 1.13, -d / 2 + 1.5);
  g.add(deskTop);
  // 等候椅（多排排椅，按房间尺寸铺开，避免大厅中间空一大片）
  const benchCols = Math.max(1, Math.min(6, Math.floor((w - 2) / 2.8)));
  const benchRows = Math.max(1, Math.min(4, Math.floor((d - 3.2) / 2.0)));
  for (let r = 0; r < benchRows; r++) {
    for (let c = 0; c < benchCols; c++) {
      const bx = -((benchCols - 1) * 2.8) / 2 + c * 2.8;
      const bz = d / 2 - 1.4 - r * 2.0;
      const bench = new THREE.Mesh(new THREE.BoxGeometry(2.2, 0.1, 0.6), MAT.fabricBlue);
      bench.position.set(bx, 0.45, bz);
      g.add(bench);
      const bback = new THREE.Mesh(new THREE.BoxGeometry(2.2, 0.5, 0.08), MAT.fabricBlue);
      bback.position.set(bx, 0.75, bz + 0.3);
      g.add(bback);
      const bleg = new THREE.Mesh(new THREE.BoxGeometry(2.2, 0.4, 0.5), MAT.metalDark);
      bleg.position.set(bx, 0.2, bz);
      g.add(bleg);
    }
  }
  // 绿植（对角摆两盆，填充大空间视觉）
  [
    [w / 2 - 0.7, -d / 2 + 0.7],
    [w / 2 - 0.7, d / 2 - 0.7],
  ].forEach(([px, pz]) => {
    const pot = new THREE.Mesh(new THREE.CylinderGeometry(0.22, 0.18, 0.36, 12), MAT.plastic);
    pot.position.set(px, 0.18, pz);
    g.add(pot);
    const leaf = new THREE.Mesh(new THREE.SphereGeometry(0.42, 12, 10), MAT.plant);
    leaf.position.set(px, 0.76, pz);
    leaf.scale.y = 1.2;
    g.add(leaf);
  });
  // 自助服务机
  const kiosk = new THREE.Mesh(new THREE.BoxGeometry(0.7, 1.4, 0.5), MAT.metalDark);
  kiosk.position.set(-w / 2 + 1.5, 0.7, 0);
  g.add(kiosk);
  const kscr = new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.35, 0.02), MAT.screen);
  kscr.position.set(-w / 2 + 1.5, 1.1, 0.26);
  g.add(kscr);
  return g;
}

// ============================================================
// 办公室：办公桌 + 椅 + 文件柜
// ============================================================
export function createOffice(w: number, d: number): THREE.Group {
  const g = new THREE.Group();
  const desk = new THREE.Mesh(new THREE.BoxGeometry(Math.min(w - 1, 1.6), 0.08, 0.7), MAT.wood);
  desk.position.set(0, 0.75, -d / 2 + 0.8);
  g.add(desk);
  // 桌腿
  [[-0.7, 0.3], [0.7, 0.3], [-0.7, -0.3], [0.7, -0.3]].forEach(([dx, dz]) => {
    const leg = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.75, 0.06), MAT.woodDark);
    leg.position.set(dx, 0.375, -d / 2 + 0.8 + dz);
    g.add(leg);
  });
  // 显示器
  const mon = new THREE.Mesh(new THREE.BoxGeometry(0.5, 0.32, 0.04), MAT.monitorBody);
  mon.position.set(0, 1.0, -d / 2 + 0.6);
  g.add(mon);
  const scr = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.27, 0.02), MAT.screen);
  scr.position.set(0, 1.0, -d / 2 + 0.57);
  g.add(scr);
  // 办公椅
  const seat = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.08, 0.45), MAT.fabricBlue);
  seat.position.set(0, 0.5, -d / 2 + 1.4);
  g.add(seat);
  const back = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.5, 0.06), MAT.fabricBlue);
  back.position.set(0, 0.78, -d / 2 + 1.62);
  g.add(back);
  // 文件柜
  const cab = new THREE.Mesh(new THREE.BoxGeometry(0.8, 1.8, 0.4), MAT.metalDark);
  cab.position.set(w / 2 - 0.6, 0.9, -d / 2 + 0.4);
  g.add(cab);
  return g;
}

// ============================================================
// 根据房间类型布置内部家具/设备
// ============================================================
export function furnishRoom(room: RoomDef): THREE.Group {
  const g = new THREE.Group();
  const { w, d, type } = room;
  switch (type) {
    case 'clinic':
    case 'treatment':
      g.add(createClinicRoom(w, d));
      break;
    case 'emergency_rescue':
    case 'emergency_observation':
      // 床位由外部按 bed 数据逐个放置，这里不加
      break;
    case 'nurse_station':
      g.add(createNurseStation(w, d));
      break;
    case 'radiology':
      g.add(createDRScanner());
      break;
    case 'lab':
      g.add(createLabRoom(w, d));
      break;
    case 'infusion':
      g.add(createInfusionArea(w, d));
      break;
    case 'pharmacy':
      g.add(createPharmacy(w, d));
      break;
    case 'lobby':
      g.add(createLobby(w, d));
      break;
    case 'office':
      g.add(createOffice(w, d));
      break;
    default:
      break;
  }
  return g;
}

// ============================================================
// 特殊房间设备覆盖（CT / MRI 单独处理，因为 radiology 默认是 DR）
// ============================================================
export function createEquipmentForRoom(room: RoomDef): THREE.Group | null {
  if (room.id === 'f1-r37') return createCTScanner();
  if (room.id === 'f1-r38') return createMRIMachine();
  return null;
}

// ============================================================
// 建筑外壳：四面外墙（下半实墙 + 上半玻璃幕墙）
// ============================================================
export function createBuildingShell(
  minX: number,
  maxX: number,
  minZ: number,
  maxZ: number,
  height = 2.4,
): THREE.Group {
  const g = new THREE.Group();
  const t = 0.3;
  const w = maxX - minX;
  const d = maxZ - minZ;
  const cx = (minX + maxX) / 2;
  const cz = (minZ + maxZ) / 2;
  // 俯视剖切风格：外墙只保留矮女儿墙，太高会变成挡视线的"相框"
  const solidH = Math.min(0.7, height);

  const makeWall = (len: number, px: number, pz: number, rotY: number) => {
    const solid = new THREE.Mesh(new THREE.BoxGeometry(len, solidH, t), MAT.wall);
    solid.position.set(px, solidH / 2, pz);
    solid.rotation.y = rotY;
    solid.castShadow = true;
    solid.receiveShadow = true;
    g.add(solid);

    // 顶部压顶（深色），与内部墙顶同色，整体轮廓统一
    const cap = new THREE.Mesh(new THREE.BoxGeometry(len, 0.08, t * 1.15), MAT.wallCap);
    cap.position.set(px, solidH + 0.04, pz);
    cap.rotation.y = rotY;
    g.add(cap);
  };

  makeWall(w + t * 2, cx, minZ - t / 2, 0);
  makeWall(w + t * 2, cx, maxZ + t / 2, 0);
  makeWall(d, minX - t / 2, cz, Math.PI / 2);
  makeWall(d, maxX + t / 2, cz, Math.PI / 2);

  return g;
}

/** 将房间类型映射到地板颜色（提高饱和度，俯视时能真正区分功能分区） */
export const ROOM_FLOOR_COLORS: Record<RoomType, string> = {
  lobby: '#a3cdf0',
  clinic: '#6f9fe8',
  emergency_rescue: '#ff6b5e',
  emergency_observation: '#ff9d8f',
  nurse_station: '#ffb14d',
  radiology: '#5fb6e8',
  lab: '#93aef0',
  service: '#86cf5c',
  infusion: '#b98af0',
  office: '#c6ced8',
  restroom: '#bcc4cc',
  amenity: '#bcc4cc',
  corridor: '#e6ebf1',
  treatment: '#ffab9f',
  pharmacy: '#ffbf5c',
  emergency_triage: '#ff8674',
};
