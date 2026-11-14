// 数字孪生 1F 场景：真实三维房间（墙/门/窗/天花板）+ 医疗设备 + 床位 + 交互
import { forwardRef, useEffect, useImperativeHandle, useRef } from 'react';
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { CSS2DRenderer, CSS2DObject } from 'three/addons/renderers/CSS2DRenderer.js';
import { rooms } from './data/floor1Rooms';
import { bedStatusColor, beds } from './data/floor1Beds';
import {
  createRoom3D,
  furnishRoom,
  createEquipmentForRoom,
  createBed3D,
  createBedsideTable,
  createPatientMonitor,
  createInfusionStand,
  createBuildingShell,
  getDoorSide,
  ROOM_FLOOR_COLORS,
} from './builders';
import type { TwinDoctor, TwinExamRoom } from '../../api/twin';
import { examRoomIdOf } from './data/twinMapping';
import {
  EXAM_STATUS_COLORS,
  DOCTOR_STATUS_COLORS,
  FALLBACK_STATUS_COLOR,
} from './data/twinTheme';

export interface TwinSceneHandle {
  flyToRoom: (roomId: string) => void;
}

interface TwinSceneProps {
  onRoomClick: (roomId: string) => void;
  flyToRoom: string | null;
  onFlyComplete: () => void;
  examRooms?: TwinExamRoom[];
  doctors?: TwinDoctor[];
}

function makeLabel(text: string): CSS2DObject {
  const div = document.createElement('div');
  div.textContent = text;
  div.style.background = 'rgba(255,255,255,0.92)';
  div.style.padding = '2px 12px';
  div.style.borderRadius = '12px';
  div.style.fontSize = '13px';
  div.style.color = '#1a1a1a';
  div.style.fontWeight = '500';
  div.style.boxShadow = '0 2px 8px rgba(0,0,0,0.12)';
  div.style.border = '1px solid rgba(255,255,255,0.3)';
  div.style.backdropFilter = 'blur(4px)';
  div.style.pointerEvents = 'none';
  div.style.whiteSpace = 'nowrap';
  return new CSS2DObject(div);
}

function makeStatusLabel(text: string, color: string): CSS2DObject {
  const div = document.createElement('div');
  div.textContent = text;
  div.style.background = color;
  div.style.color = '#fff';
  div.style.padding = '1px 8px';
  div.style.borderRadius = '10px';
  div.style.fontSize = '11px';
  div.style.fontWeight = '600';
  div.style.boxShadow = '0 1px 4px rgba(0,0,0,0.2)';
  div.style.pointerEvents = 'none';
  div.style.whiteSpace = 'nowrap';
  return new CSS2DObject(div);
}

/** 地面网格贴图：让楼板读起来像"铺了地砖的楼层地面"，而不是一块空水泥地 */
function makeFloorGridTexture(): THREE.CanvasTexture {
  const size = 128;
  const c = document.createElement('canvas');
  c.width = size;
  c.height = size;
  const ctx = c.getContext('2d')!;
  ctx.fillStyle = '#cfd7e0';
  ctx.fillRect(0, 0, size, size);
  ctx.strokeStyle = 'rgba(82,96,112,0.75)';
  ctx.lineWidth = 3;
  ctx.strokeRect(0, 0, size, size);
  ctx.strokeStyle = 'rgba(82,96,112,0.3)';
  ctx.lineWidth = 1;
  ctx.beginPath();
  ctx.moveTo(size / 2, 0);
  ctx.lineTo(size / 2, size);
  ctx.moveTo(0, size / 2);
  ctx.lineTo(size, size / 2);
  ctx.stroke();
  const tex = new THREE.CanvasTexture(c);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  return tex;
}

/** 重建医生/检查室状态标签 */
function rebuildStatusLabels(statusGroup: THREE.Group, examRooms: TwinExamRoom[], doctors: TwinDoctor[]) {
  statusGroup.children.slice().forEach((c) => {
    statusGroup.remove(c);
    ((c as CSS2DObject).element as HTMLElement)?.remove();
  });

  examRooms.forEach((er) => {
    const roomId = examRoomIdOf(er.roomType);
    if (!roomId) return;
    const room = rooms.find((r) => r.id === roomId);
    if (!room) return;
    const label = makeStatusLabel(`${er.name} ${er.status}`, EXAM_STATUS_COLORS[er.status] || FALLBACK_STATUS_COLOR);
    label.position.set(room.x, 3.4, room.z);
    statusGroup.add(label);
  });

  const clinics = rooms.filter((r) => r.type === 'clinic').slice(0, 12);
  doctors.slice(0, 12).forEach((doc, i) => {
    const room = clinics[i];
    if (!room) return;
    const label = makeStatusLabel(`${doc.name}·${doc.status}`, DOCTOR_STATUS_COLORS[doc.status] || FALLBACK_STATUS_COLOR);
    label.position.set(room.x, 3.4, room.z);
    statusGroup.add(label);
  });
}

const TwinScene = forwardRef<TwinSceneHandle, TwinSceneProps>(
  ({ onRoomClick, flyToRoom, onFlyComplete, examRooms = [], doctors = [] }, ref) => {
    const containerRef = useRef<HTMLDivElement>(null);
    const cameraRef = useRef<THREE.PerspectiveCamera | null>(null);
    const controlsRef = useRef<OrbitControls | null>(null);
    const roomFloorMeshesRef = useRef<Map<string, THREE.Mesh>>(new Map());
    const roomOutlinesRef = useRef<Map<string, THREE.LineSegments>>(new Map());
    const roomGroupsRef = useRef<Map<string, THREE.Group>>(new Map());
    const animatingRef = useRef(false);
    const statusGroupRef = useRef<THREE.Group | null>(null);
    const examRoomsRef = useRef(examRooms);
    const doctorsRef = useRef(doctors);
    examRoomsRef.current = examRooms;
    doctorsRef.current = doctors;
    const onRoomClickRef = useRef(onRoomClick);
    const onFlyCompleteRef = useRef(onFlyComplete);
    onRoomClickRef.current = onRoomClick;
    onFlyCompleteRef.current = onFlyComplete;

    const flyTo = (roomId: string) => {
      const camera = cameraRef.current;
      const controls = controlsRef.current;
      if (!camera || !controls || animatingRef.current) return;
      const room = rooms.find((r) => r.id === roomId);
      if (!room) return;

      const targetPos = new THREE.Vector3(room.x, 8, room.z + 15);
      const startPos = camera.position.clone();
      const duration = 1200;
      const startTime = Date.now();

      const animateFly = () => {
        const elapsed = Date.now() - startTime;
        const progress = Math.min(elapsed / duration, 1);
        const eased =
          progress < 0.5 ? 4 * progress * progress * progress : 1 - Math.pow(-2 * progress + 2, 3) / 2;

        camera.position.lerpVectors(startPos, targetPos, eased);
        controls.target.set(room.x, 0, room.z);
        controls.update();

        if (progress < 1) {
          requestAnimationFrame(animateFly);
        } else {
          onFlyCompleteRef.current();
        }
      };

      animatingRef.current = true;
      animateFly();
      setTimeout(() => {
        animatingRef.current = false;
      }, duration + 100);
    };

    useImperativeHandle(ref, () => ({ flyToRoom: flyTo }));

    useEffect(() => {
      const container = containerRef.current;
      if (!container) return;

      const width = container.clientWidth || 800;
      const height = container.clientHeight || 600;

      const scene = new THREE.Scene();
      scene.background = new THREE.Color('#eaf2f8');
      scene.fog = new THREE.Fog('#eaf2f8', 80, 180);

      const camera = new THREE.PerspectiveCamera(48, width / height, 0.1, 1000);
      camera.position.set(10, 48, 52);
      camera.lookAt(4, 0, 4);
      cameraRef.current = camera;

      const renderer = new THREE.WebGLRenderer({ antialias: true, preserveDrawingBuffer: true });
      renderer.setSize(width, height);
      renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 0.9;
      container.appendChild(renderer.domElement);

      // DEV 专用：暴露渲染器，便于自动化截图核验（不影响生产构建）
      if (import.meta.env.DEV) {
        const dbg = window as unknown as Record<string, unknown>;
        dbg.__twinRenderer = renderer;
        dbg.__twinCamera = camera;
        dbg.__twinScene = scene;
      }

      const labelRenderer = new CSS2DRenderer();
      labelRenderer.setSize(width, height);
      labelRenderer.domElement.style.position = 'absolute';
      labelRenderer.domElement.style.top = '0';
      labelRenderer.domElement.style.left = '0';
      labelRenderer.domElement.style.pointerEvents = 'none';
      container.appendChild(labelRenderer.domElement);

      // ---- 灯光（主光有方向性，让墙在房间里投出阴影，才有立体感） ----
      scene.add(new THREE.AmbientLight(0xffffff, 0.3));
      const dirLight = new THREE.DirectionalLight(0xfff5e0, 1.0);
      dirLight.position.set(30, 50, 40);
      dirLight.castShadow = true;
      dirLight.shadow.mapSize.width = 2048;
      dirLight.shadow.mapSize.height = 2048;
      dirLight.shadow.camera.left = -50;
      dirLight.shadow.camera.right = 50;
      dirLight.shadow.camera.top = 50;
      dirLight.shadow.camera.bottom = -50;
      dirLight.shadow.camera.near = 0.5;
      dirLight.shadow.camera.far = 150;
      dirLight.shadow.bias = -0.0005;
      scene.add(dirLight);
      const fillLight = new THREE.DirectionalLight(0x88aaff, 0.28);
      fillLight.position.set(-30, 20, -20);
      scene.add(fillLight);
      // 半球光，让墙面更柔和
      const hemi = new THREE.HemisphereLight(0xb1e1ff, 0x444444, 0.18);
      scene.add(hemi);

      // ---- 地面 ----
      const ground = new THREE.Mesh(
        new THREE.PlaneGeometry(160, 120),
        new THREE.MeshStandardMaterial({ color: 0x94a1af, roughness: 1.0, metalness: 0.0 }),
      );
      ground.rotation.x = -Math.PI / 2;
      ground.position.y = -0.12;
      ground.receiveShadow = true;
      scene.add(ground);

      // 楼层楼板：按实际房间包围盒计算，避免出现大片空洞灰底
      const bx1 = Math.min(...rooms.map((r) => r.x - r.w / 2));
      const bx2 = Math.max(...rooms.map((r) => r.x + r.w / 2));
      const bz1 = Math.min(...rooms.map((r) => r.z - r.d / 2));
      const bz2 = Math.max(...rooms.map((r) => r.z + r.d / 2));
      const slabW = bx2 - bx1 + 2;
      const slabD = bz2 - bz1 + 2;
      const gridTex = makeFloorGridTexture();
      // 每 2m 一块地砖
      gridTex.repeat.set(Math.round(slabW / 2), Math.round(slabD / 2));
      const floorSlab = new THREE.Mesh(
        new THREE.BoxGeometry(slabW, 0.2, slabD),
        new THREE.MeshStandardMaterial({ map: gridTex, roughness: 0.85, metalness: 0.0 }),
      );
      floorSlab.position.set((bx1 + bx2) / 2, -0.1, (bz1 + bz2) / 2);
      floorSlab.receiveShadow = true;
      scene.add(floorSlab);

      // 建筑外壳（矮女儿墙 + 深色压顶），勾出整层的建筑轮廓
      scene.add(createBuildingShell(bx1 - 1, bx2 + 1, bz1 - 1, bz2 + 1, 2.4));

      // 外部地面：铺满视野，避免相机边缘露出背景接缝
      ground.geometry.dispose();
      ground.geometry = new THREE.PlaneGeometry(220, 180);
      ground.position.set((bx1 + bx2) / 2, -0.12, (bz1 + bz2) / 2);

      // ---- 生成房间 ----
      const roomFloorMeshes = new Map<string, THREE.Mesh>();
      const roomOutlines = new Map<string, THREE.LineSegments>();
      const roomGroups = new Map<string, THREE.Group>();

      rooms.forEach((room) => {
        const group = new THREE.Group();
        group.position.set(room.x, 0, room.z);

        // 地板颜色
        const floorColor = ROOM_FLOOR_COLORS[room.type] || '#D9D9D9';
        const doorSide = getDoorSide(room);

        // 三维房间（墙/门/窗/天花板/灯具）
        const room3d = createRoom3D(room, floorColor, doorSide);
        group.add(room3d);

        // 找到地板 mesh 用于 raycaster 命中 + 悬停高亮
        const floorMesh = room3d.children.find((c) => c.userData.kind === 'floor') as THREE.Mesh | undefined;
        if (floorMesh) {
          floorMesh.userData = { roomId: room.id };
          roomFloorMeshes.set(room.id, floorMesh);
        }

        // 房间轮廓线（地面边缘，用于悬停高亮）
        const outlineGeo = new THREE.EdgesGeometry(new THREE.BoxGeometry(room.w, 0.001, room.d));
        const outline = new THREE.LineSegments(
          outlineGeo,
          new THREE.LineBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.0 }),
        );
        outline.position.set(0, 0.13, 0);
        outline.userData = { roomId: room.id };
        group.add(outline);
        roomOutlines.set(room.id, outline);

        // 家具/设备布置
        const furniture = furnishRoom(room);
        group.add(furniture);

        // 特殊设备覆盖（CT / MRI）
        const specialEquip = createEquipmentForRoom(room);
        if (specialEquip) {
          group.add(specialEquip);
        }

        scene.add(group);
        roomGroups.set(room.id, group);

        // 房间名称标签（悬于天花板上方）
        const label = makeLabel(room.name);
        label.position.set(room.x, 3.6, room.z);
        scene.add(label);
      });

      roomFloorMeshesRef.current = roomFloorMeshes;
      roomOutlinesRef.current = roomOutlines;
      roomGroupsRef.current = roomGroups;

      // ---- 生成床位（真实三维床 + 床头柜 + 监护仪 + 输液架） ----
      beds.forEach((bed) => {
        const room = rooms.find((r) => r.id === bed.roomId);
        if (!room) return;
        const statusColor = bedStatusColor[bed.status] || '#D9D9D9';

        const roomBeds = beds.filter((b) => b.roomId === bed.roomId);
        const idx = roomBeds.indexOf(bed);
        const cols = Math.ceil(Math.sqrt(roomBeds.length));
        const row = Math.floor(idx / cols);
        const col = idx % cols;

        // 床位尺寸：宽 1.0(x) × 长 2.1(z)，按网格排列
        const spacingX = 1.8;
        const spacingZ = 2.5;
        const totalW = (cols - 1) * spacingX;
        const totalD = (Math.ceil(roomBeds.length / cols) - 1) * spacingZ;
        const offsetX = -totalW / 2 + col * spacingX;
        const offsetZ = -totalD / 2 + row * spacingZ;

        const bedGroup = new THREE.Group();
        bedGroup.position.set(offsetX, 0, offsetZ);

        // 床
        const bedMesh = createBed3D(statusColor);
        bedGroup.add(bedMesh);

        // 床头柜（床的右侧）
        const table = createBedsideTable();
        table.position.set(0.7, 0, -0.6);
        bedGroup.add(table);

        // 监护仪（床头右侧）
        const monitor = createPatientMonitor();
        monitor.position.set(0.6, 0, -1.1);
        bedGroup.add(monitor);

        // 输液架（床尾左侧）
        const iv = createInfusionStand();
        iv.position.set(-0.6, 0, 1.1);
        bedGroup.add(iv);

        // 床位 patient/diagnosis 数据挂到 bedGroup 上
        bedGroup.userData = { bedId: bed.id, patient: bed.patient, diagnosis: bed.diagnosis, status: bed.status };

        // 放到房间内
        const roomGroup = roomGroups.get(room.id);
        if (roomGroup) roomGroup.add(bedGroup);
      });

      // ---- 状态标签容器 ----
      const statusGroup = new THREE.Group();
      scene.add(statusGroup);
      statusGroupRef.current = statusGroup;

      // ---- OrbitControls ----
      const controls = new OrbitControls(camera, renderer.domElement);
      controls.enableDamping = true;
      controls.dampingFactor = 0.08;
      controls.maxPolarAngle = Math.PI / 2.1;
      controls.minDistance = 5;
      controls.maxDistance = 120;
      controls.target.set(4, 0, 4);
      controlsRef.current = controls;

      // ---- Raycaster 点击 + 悬停 ----
      const raycaster = new THREE.Raycaster();
      const mouse = new THREE.Vector2();

      const updateMouse = (event: MouseEvent) => {
        const rect = renderer.domElement.getBoundingClientRect();
        mouse.x = ((event.clientX - rect.left) / rect.width) * 2 - 1;
        mouse.y = -((event.clientY - rect.top) / rect.height) * 2 + 1;
      };

      const setRoomHighlight = (roomId: string | null) => {
        roomOutlines.forEach((outline) => {
          const mat = outline.material as THREE.LineBasicMaterial;
          mat.color.set(roomId && outline.userData.roomId === roomId ? 0x1890ff : 0xffffff);
          mat.opacity = roomId && outline.userData.roomId === roomId ? 1.0 : 0.0;
        });
        // 地板悬停发光
        roomFloorMeshes.forEach((mesh) => {
          const mat = mesh.material as THREE.MeshStandardMaterial;
          if (roomId && mesh.userData.roomId === roomId) {
            mat.emissive = new THREE.Color(0x1890ff);
            mat.emissiveIntensity = 0.25;
          } else {
            mat.emissive = new THREE.Color(0x000000);
            mat.emissiveIntensity = 0;
          }
        });
      };

      const onClick = (event: MouseEvent) => {
        if (event.target !== renderer.domElement) return;
        updateMouse(event);
        raycaster.setFromCamera(mouse, camera);
        const intersects = raycaster.intersectObjects(Array.from(roomFloorMeshes.values()));
        if (intersects.length > 0) {
          const roomId = intersects[0].object.userData.roomId as string;
          if (roomId) onRoomClickRef.current(roomId);
        }
      };

      const onMouseMove = (event: MouseEvent) => {
        updateMouse(event);
        raycaster.setFromCamera(mouse, camera);
        const intersects = raycaster.intersectObjects(Array.from(roomFloorMeshes.values()));
        if (intersects.length > 0) {
          const roomId = intersects[0].object.userData.roomId as string;
          setRoomHighlight(roomId);
        } else {
          setRoomHighlight(null);
        }
      };

      renderer.domElement.addEventListener('click', onClick);
      renderer.domElement.addEventListener('mousemove', onMouseMove);

      // ---- 动画循环 ----
      let raf = 0;
      const animate = () => {
        raf = requestAnimationFrame(animate);
        controls.update();
        renderer.render(scene, camera);
        labelRenderer.render(scene, camera);
      };
      animate();

      // ---- 窗口自适应（ResizeObserver 优先） ----
      const onResize = () => {
        const w = container.clientWidth;
        const h = container.clientHeight;
        if (w === 0 || h === 0) return;
        camera.aspect = w / h;
        camera.updateProjectionMatrix();
        renderer.setSize(w, h);
        labelRenderer.setSize(w, h);
      };
      const ro = new ResizeObserver(onResize);
      ro.observe(container);
      window.addEventListener('resize', onResize);

      return () => {
        cancelAnimationFrame(raf);
        ro.disconnect();
        window.removeEventListener('resize', onResize);
        renderer.domElement.removeEventListener('click', onClick);
        renderer.domElement.removeEventListener('mousemove', onMouseMove);
        controls.dispose();
        renderer.dispose();
        labelRenderer.domElement.remove();
        renderer.domElement.remove();
      };
    }, []);

    useEffect(() => {
      if (flyToRoom) flyTo(flyToRoom);
      // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [flyToRoom]);

    useEffect(() => {
      if (statusGroupRef.current) {
        rebuildStatusLabels(statusGroupRef.current, examRoomsRef.current, doctorsRef.current);
      }
    }, [examRooms, doctors]);

    return <div ref={containerRef} style={{ width: '100%', height: '100%', position: 'relative' }} />;
  },
);

TwinScene.displayName = 'TwinScene';

export default TwinScene;
