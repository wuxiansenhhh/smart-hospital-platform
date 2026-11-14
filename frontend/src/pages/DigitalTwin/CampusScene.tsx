// 医院园区级数字孪生场景（智慧医院 2.0）
// 程序化生成 7 栋建筑（楼体/玻璃幕墙/楼层线/屋顶/入口）+ 道路 + 绿化 + 停车场 + 患者标记 + 白天/夜晚
import { forwardRef, useEffect, useImperativeHandle, useRef } from 'react';
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { CSS2DRenderer, CSS2DObject } from 'three/addons/renderers/CSS2DRenderer.js';
import { buildings, buildingTypeLabel } from './data/buildings';
import type { TwinPatient } from '../../api/twin';

export interface CampusSceneHandle {
  flyToBuilding: (buildingId: string) => void;
}

interface CampusSceneProps {
  onBuildingClick: (buildingId: string) => void;
  flyToBuilding: string | null;
  onFlyComplete: () => void;
  patients?: TwinPatient[];
  dayNight?: 'day' | 'night';
}

const PATIENT_CATEGORY_COLOR: Record<string, string> = {
  inpatient: '#9C27B0',
  rescue: '#FF4D4F',
  observation: '#FF9800',
  emergency: '#FF7043',
};

function makeLabel(text: string, color = '#1a1a1a', bg = 'rgba(255,255,255,0.9)'): CSS2DObject {
  const div = document.createElement('div');
  div.textContent = text;
  div.style.background = bg;
  div.style.padding = '2px 12px';
  div.style.borderRadius = '12px';
  div.style.fontSize = '13px';
  div.style.color = color;
  div.style.fontWeight = '600';
  div.style.boxShadow = '0 2px 8px rgba(0,0,0,0.12)';
  div.style.pointerEvents = 'none';
  div.style.whiteSpace = 'nowrap';
  return new CSS2DObject(div);
}

/** 程序化生成一栋建筑（低多边形楼体 + 玻璃幕墙 + 楼层线 + 屋顶 + 入口） */
function buildBuildingMesh(b: typeof buildings[number], scene: THREE.Scene, labelMap: Map<string, CSS2DObject>) {
  const group = new THREE.Group();
  const h = b.floors * b.floorHeight;
  const buildingId = b.id;

  // 主体
  const body = new THREE.Mesh(
    new THREE.BoxGeometry(b.w, h, b.d),
    new THREE.MeshStandardMaterial({ color: new THREE.Color(b.color), roughness: 0.7, metalness: 0.1 }),
  );
  body.position.y = h / 2;
  body.castShadow = true;
  body.receiveShadow = true;
  body.userData = { buildingId };
  group.add(body);

  // 玻璃幕墙（每层一条横向玻璃带，夜晚会亮起）
  const windows: THREE.Mesh[] = [];
  for (let f = 0; f < b.floors; f++) {
    const y = f * b.floorHeight + b.floorHeight * 0.55;
    const glass = new THREE.Mesh(
      new THREE.BoxGeometry(b.w + 0.06, b.floorHeight * 0.45, b.d + 0.06),
      new THREE.MeshStandardMaterial({
        color: 0x0e2a47,
        roughness: 0.15,
        metalness: 0.4,
        emissive: 0x0a2036,
        emissiveIntensity: 0.2,
        transparent: true,
        opacity: 0.85,
      }),
    );
    glass.position.y = y;
    glass.userData = { isWindow: true };
    group.add(glass);
    windows.push(glass);
  }

  // 楼层线
  for (let f = 1; f < b.floors; f++) {
    const y = f * b.floorHeight;
    const lineGeo = new THREE.BoxGeometry(b.w + 0.08, 0.08, b.d + 0.08);
    const line = new THREE.Mesh(lineGeo, new THREE.MeshStandardMaterial({ color: 0xffffff, roughness: 0.5 }));
    line.position.y = y;
    group.add(line);
  }

  // 屋顶
  const roof = new THREE.Mesh(
    new THREE.BoxGeometry(b.w + 0.4, 0.4, b.d + 0.4),
    new THREE.MeshStandardMaterial({ color: 0xd9d9d9, roughness: 0.6 }),
  );
  roof.position.y = h + 0.2;
  roof.castShadow = true;
  group.add(roof);

  // 入口
  const entrance = new THREE.Mesh(
    new THREE.BoxGeometry(Math.min(6, b.w * 0.5), 2.4, 0.4),
    new THREE.MeshStandardMaterial({ color: 0x333333, roughness: 0.3, metalness: 0.3 }),
  );
  entrance.position.set(0, 1.2, b.d / 2 + 0.2);
  group.add(entrance);

  group.position.set(b.x, 0, b.z);
  scene.add(group);

  // 建筑名称标签（屋顶上方）
  const label = makeLabel(b.shortName, '#fff', 'rgba(15,43,70,0.85)');
  label.position.set(b.x, h + 1.8, b.z);
  scene.add(label);
  labelMap.set(buildingId, label);

  return { group, windows };
}

const CampusScene = forwardRef<CampusSceneHandle, CampusSceneProps>(
  ({ onBuildingClick, flyToBuilding, onFlyComplete, patients = [], dayNight = 'day' }, ref) => {
    const containerRef = useRef<HTMLDivElement>(null);
    const cameraRef = useRef<THREE.PerspectiveCamera | null>(null);
    const controlsRef = useRef<OrbitControls | null>(null);
    const buildingMeshesRef = useRef<Map<string, THREE.Object3D>>(new Map());
    const windowsRef = useRef<THREE.Mesh[]>([]);
    const patientGroupRef = useRef<THREE.Group | null>(null);
    const ambientRef = useRef<THREE.AmbientLight | null>(null);
    const dirLightRef = useRef<THREE.DirectionalLight | null>(null);
    const backgroundRef = useRef<THREE.Color | null>(null);
    const sceneRef = useRef<THREE.Scene | null>(null);
    const onBuildingClickRef = useRef(onBuildingClick);
    const onFlyCompleteRef = useRef(onFlyComplete);
    onBuildingClickRef.current = onBuildingClick;
    onFlyCompleteRef.current = onFlyComplete;
    const patientsRef = useRef(patients);
    patientsRef.current = patients;

    const flyTo = (buildingId: string) => {
      const camera = cameraRef.current;
      const controls = controlsRef.current;
      if (!camera || !controls) return;
      const b = buildings.find((x) => x.id === buildingId);
      if (!b) return;
      const targetPos = new THREE.Vector3(b.x, b.floors * b.floorHeight * 0.8, b.z + b.d + 18);
      const startPos = camera.position.clone();
      const startTarget = controls.target.clone();
      const endTarget = new THREE.Vector3(b.x, b.floors * b.floorHeight * 0.4, b.z);
      const duration = 1200;
      const startTime = Date.now();
      const animateFly = () => {
        const elapsed = Date.now() - startTime;
        const p = Math.min(elapsed / duration, 1);
        const eased = p < 0.5 ? 4 * p * p * p : 1 - Math.pow(-2 * p + 2, 3) / 2;
        camera.position.lerpVectors(startPos, targetPos, eased);
        controls.target.lerpVectors(startTarget, endTarget, eased);
        controls.update();
        if (p < 1) requestAnimationFrame(animateFly);
        else onFlyCompleteRef.current();
      };
      animateFly();
    };

    useImperativeHandle(ref, () => ({ flyToBuilding: flyTo }));

    useEffect(() => {
      const container = containerRef.current;
      if (!container) return;

      const scene = new THREE.Scene();
      const isNight = dayNight === 'night';
      const bg = new THREE.Color(isNight ? '#0a1628' : '#dfe8f0');
      scene.background = bg;
      scene.fog = new THREE.Fog(bg, 120, 320);
      sceneRef.current = scene;
      backgroundRef.current = bg;

      const width = container.clientWidth;
      const height = container.clientHeight;
      const camera = new THREE.PerspectiveCamera(50, width / height, 0.1, 1000);
      camera.position.set(0, 90, 110);
      camera.lookAt(0, 0, 0);
      cameraRef.current = camera;

      const renderer = new THREE.WebGLRenderer({ antialias: true });
      renderer.setSize(width, height);
      renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = isNight ? 1.0 : 1.1;
      container.appendChild(renderer.domElement);

      const labelRenderer = new CSS2DRenderer();
      labelRenderer.setSize(width, height);
      labelRenderer.domElement.style.position = 'absolute';
      labelRenderer.domElement.style.top = '0';
      labelRenderer.domElement.style.left = '0';
      labelRenderer.domElement.style.pointerEvents = 'none';
      container.appendChild(labelRenderer.domElement);

      // 灯光
      const ambient = new THREE.AmbientLight(0xffffff, isNight ? 0.25 : 0.65);
      scene.add(ambient);
      ambientRef.current = ambient;
      const dirLight = new THREE.DirectionalLight(0xffffff, isNight ? 0.3 : 1.3);
      dirLight.position.set(60, 100, 50);
      dirLight.castShadow = true;
      dirLight.shadow.mapSize.width = 2048;
      dirLight.shadow.mapSize.height = 2048;
      dirLight.shadow.camera.left = -120;
      dirLight.shadow.camera.right = 120;
      dirLight.shadow.camera.top = 120;
      dirLight.shadow.camera.bottom = -120;
      dirLight.shadow.camera.far = 400;
      scene.add(dirLight);
      dirLightRef.current = dirLight;

      // 地面
      const ground = new THREE.Mesh(
        new THREE.PlaneGeometry(240, 240),
        new THREE.MeshStandardMaterial({ color: 0x33403f, roughness: 0.9 }),
      );
      ground.rotation.x = -Math.PI / 2;
      ground.position.y = -0.05;
      ground.receiveShadow = true;
      scene.add(ground);

      // 道路（十字主干道 + 环形辅路）
      const roadMat = new THREE.MeshStandardMaterial({ color: 0x3a3f45, roughness: 0.8 });
      const addRoad = (w: number, len: number, x: number, z: number, rotY = 0) => {
        const r = new THREE.Mesh(new THREE.PlaneGeometry(w, len), roadMat);
        r.rotation.x = -Math.PI / 2;
        r.rotation.z = rotY;
        r.position.set(x, 0.01, z);
        r.receiveShadow = true;
        scene.add(r);
      };
      addRoad(6, 200, 0, 0); // 东西向
      addRoad(6, 200, 0, 0, Math.PI / 2); // 南北向
      addRoad(4, 60, -24, -12, Math.PI / 2);

      // 绿化带
      const treeGroup = new THREE.Group();
      const treeMat = new THREE.MeshStandardMaterial({ color: 0x2e7d32, roughness: 0.8 });
      const trunkMat = new THREE.MeshStandardMaterial({ color: 0x5d4037, roughness: 0.9 });
      const treePositions = [
        [-40, 30], [-40, 40], [-30, 40], [40, -30], [40, -40], [30, -40],
        [-40, -40], [40, 40], [0, 40], [0, -40], [-44, 0], [44, 0],
      ];
      treePositions.forEach(([x, z]) => {
        const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.4, 0.5, 2, 6), trunkMat);
        trunk.position.set(x, 1, z);
        const crown = new THREE.Mesh(new THREE.SphereGeometry(1.6, 8, 6), treeMat);
        crown.position.set(x, 3, z);
        crown.castShadow = true;
        treeGroup.add(trunk);
        treeGroup.add(crown);
      });
      scene.add(treeGroup);

      // 停车场
      const parking = new THREE.Mesh(
        new THREE.PlaneGeometry(16, 24),
        new THREE.MeshStandardMaterial({ color: 0x2b2f33, roughness: 0.85 }),
      );
      parking.rotation.x = -Math.PI / 2;
      parking.position.set(34, 0.01, 24);
      parking.receiveShadow = true;
      scene.add(parking);

      // 建筑 + 标签
      const labelMap = new Map<string, CSS2DObject>();
      const meshMap = new Map<string, THREE.Object3D>();
      const allWindows: THREE.Mesh[] = [];
      buildings.forEach((b) => {
        const { group, windows } = buildBuildingMesh(b, scene, labelMap);
        meshMap.set(b.id, group);
        allWindows.push(...windows);
      });
      buildingMeshesRef.current = meshMap;
      windowsRef.current = allWindows;

      // 患者标记组
      const patientGroup = new THREE.Group();
      scene.add(patientGroup);
      patientGroupRef.current = patientGroup;

      const controls = new OrbitControls(camera, renderer.domElement);
      controls.enableDamping = true;
      controls.dampingFactor = 0.08;
      controls.maxPolarAngle = Math.PI / 2.05;
      controls.minDistance = 15;
      controls.maxDistance = 300;
      controls.target.set(0, 0, 0);
      controlsRef.current = controls;

      // 点击建筑
      const raycaster = new THREE.Raycaster();
      const mouse = new THREE.Vector2();
      const onClick = (event: MouseEvent) => {
        if (event.target !== renderer.domElement) return;
        const rect = renderer.domElement.getBoundingClientRect();
        mouse.x = ((event.clientX - rect.left) / rect.width) * 2 - 1;
        mouse.y = -((event.clientY - rect.top) / rect.height) * 2 + 1;
        raycaster.setFromCamera(mouse, camera);
        const objs: THREE.Object3D[] = [];
        meshMap.forEach((g) => g.traverse((o) => objs.push(o)));
        const intersects = raycaster.intersectObjects(objs, true);
        if (intersects.length > 0) {
          let node = intersects[0].object;
          while (node && !node.userData.buildingId) node = node.parent as THREE.Object3D;
          if (node?.userData.buildingId) onBuildingClickRef.current(node.userData.buildingId);
        }
      };
      renderer.domElement.addEventListener('click', onClick);

      let raf = 0;
      const animate = () => {
        raf = requestAnimationFrame(animate);
        controls.update();
        renderer.render(scene, camera);
        labelRenderer.render(scene, camera);
      };
      animate();

      const onResize = () => {
        const w = container.clientWidth;
        const h = container.clientHeight;
        camera.aspect = w / h;
        camera.updateProjectionMatrix();
        renderer.setSize(w, h);
        labelRenderer.setSize(w, h);
      };
      window.addEventListener('resize', onResize);

      return () => {
        cancelAnimationFrame(raf);
        window.removeEventListener('resize', onResize);
        renderer.domElement.removeEventListener('click', onClick);
        controls.dispose();
        renderer.dispose();
        labelRenderer.domElement.remove();
        renderer.domElement.remove();
      };
      // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // 飞行定位
    useEffect(() => {
      if (flyToBuilding) flyTo(flyToBuilding);
      // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [flyToBuilding]);

    // 患者标记刷新
    useEffect(() => {
      const group = patientGroupRef.current;
      if (!group) return;
      group.children.slice().forEach((c) => {
        group.remove(c);
        if ((c as CSS2DObject).element) ((c as CSS2DObject).element as HTMLElement).remove();
      });
      patientsRef.current.forEach((p, i) => {
        const b = buildings.find((x) => x.shortName === p.building);
        if (!b) return;
        const color = PATIENT_CATEGORY_COLOR[p.category] || '#1677ff';
        const dot = new THREE.Mesh(
          new THREE.SphereGeometry(0.9, 8, 8),
          new THREE.MeshStandardMaterial({ color: new THREE.Color(color), emissive: new THREE.Color(color), emissiveIntensity: 0.6 }),
        );
        const offset = i * 1.6;
        dot.position.set(b.x + (offset % 6) - 4, b.floors * b.floorHeight + 2, b.z + b.d / 2 + 1.5);
        group.add(dot);
        const lbl = makeLabel(p.name, '#fff', color);
        lbl.position.copy(dot.position).add(new THREE.Vector3(0, 1.8, 0));
        group.add(lbl);
      });
    }, [patients]);

    // 白天/夜晚切换
    useEffect(() => {
      const night = dayNight === 'night';
      if (backgroundRef.current) backgroundRef.current.set(night ? '#0a1628' : '#dfe8f0');
      const fog = sceneRef.current?.fog as THREE.Fog | null;
      if (fog) fog.color.set(night ? '#0a1628' : '#dfe8f0');
      if (ambientRef.current) ambientRef.current.intensity = night ? 0.25 : 0.65;
      if (dirLightRef.current) dirLightRef.current.intensity = night ? 0.3 : 1.3;
      windowsRef.current.forEach((w) => {
        const m = w.material as THREE.MeshStandardMaterial;
        m.emissiveIntensity = night ? 1.6 : 0.2;
        m.emissive.set(night ? 0xffd9a0 : 0x0a2036);
      });
    }, [dayNight]);

    return <div ref={containerRef} style={{ width: '100%', height: '100%', position: 'relative' }} />;
  },
);

CampusScene.displayName = 'CampusScene';

export default CampusScene;
