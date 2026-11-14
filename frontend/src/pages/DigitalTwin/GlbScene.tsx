import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';

type Props = { src: string; kind: 'campus' | 'floor'; onSelect: (data: Record<string, unknown> | null) => void };

/** GLB renderer with extras based picking and deterministic WebGL lifecycle. */
export default function GlbScene({ src, kind, onSelect }: Props) {
  const host = useRef<HTMLDivElement>(null);
  const onSelectRef = useRef(onSelect);
  const [state, setState] = useState({ loading: true, progress: 0, error: '' });
  onSelectRef.current = onSelect;

  useEffect(() => {
    const element = host.current;
    if (!element) return;
    let disposed = false;
    let raf = 0;
    let root: THREE.Object3D | null = null;
    const scene = new THREE.Scene();
    scene.background = new THREE.Color(kind === 'campus' ? '#dfe8f0' : '#eaf2f8');
    const camera = new THREE.PerspectiveCamera(48, element.clientWidth / Math.max(element.clientHeight, 1), 0.1, 1200);
    if (kind === 'campus') camera.position.set(75, 75, 95);
    else camera.position.set(18, 48, 52);
    const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: false });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    renderer.setSize(element.clientWidth || 800, element.clientHeight || 600);
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    element.appendChild(renderer.domElement);
    scene.add(new THREE.HemisphereLight(0xffffff, 0x68727c, 2.1));
    const key = new THREE.DirectionalLight(0xffffff, 2.2);
    key.position.set(50, 80, 40);
    scene.add(key);
    const controls = new OrbitControls(camera, renderer.domElement);
    controls.enableDamping = true;
    controls.target.set(0, 0, 0);
    const resize = () => {
      if (!element.clientWidth || !element.clientHeight) return;
      camera.aspect = element.clientWidth / element.clientHeight;
      camera.updateProjectionMatrix();
      renderer.setSize(element.clientWidth, element.clientHeight);
    };
    const observer = new ResizeObserver(resize);
    observer.observe(element);
    const raycaster = new THREE.Raycaster();
    const pointer = new THREE.Vector2();
    const click = (event: MouseEvent) => {
      const rect = renderer.domElement.getBoundingClientRect();
      pointer.set(((event.clientX - rect.left) / rect.width) * 2 - 1, -((event.clientY - rect.top) / rect.height) * 2 + 1);
      raycaster.setFromCamera(pointer, camera);
      const hit = raycaster.intersectObjects(root ? [root] : [], true)[0];
      if (!hit) { onSelectRef.current(null); return; }
      let node: THREE.Object3D | null = hit.object;
      while (node) {
        const data = node.userData as Record<string, unknown>;
        if (kind === 'campus' && data.buildingId) { onSelectRef.current(data); return; }
        if (kind === 'floor') {
          const resolved: Record<string, unknown> = {};
          let candidate: THREE.Object3D | null = node;
          while (candidate) {
            Object.assign(resolved, candidate.userData);
            if (candidate.userData.bedId || candidate.userData.equipmentId || candidate.userData.objectType === 'bed' || candidate.userData.objectType === 'equipment' || candidate.userData.objectType === 'room') break;
            candidate = candidate.parent;
          }
          if (resolved.bedId || resolved.equipmentId || resolved.roomId || resolved.objectType === 'bed' || resolved.objectType === 'equipment' || resolved.objectType === 'room') { onSelectRef.current(resolved); return; }
        }
        node = node.parent;
      }
    };
    renderer.domElement.addEventListener('click', click);
    const loader = new GLTFLoader();
    loader.load(src, (gltf) => {
      if (disposed) { disposeTree(gltf.scene); return; }
      root = gltf.scene;
      scene.add(root);
      const box = new THREE.Box3().setFromObject(root);
      const center = box.getCenter(new THREE.Vector3());
      const size = box.getSize(new THREE.Vector3());
      controls.target.copy(center);
      const max = Math.max(size.x, size.y, size.z);
      camera.position.set(center.x + max * 0.9, center.y + max * 0.85, center.z + max * 1.15);
      camera.near = Math.max(0.01, max / 1000); camera.far = max * 20; camera.updateProjectionMatrix();
      setState({ loading: false, progress: 100, error: '' });
    }, (event) => { if (!disposed && event.total) setState((v) => ({ ...v, progress: Math.round(event.loaded / event.total * 100) })); },
    (error) => { if (!disposed) setState({ loading: false, progress: 0, error: `模型加载失败：${String(error)}` }); });
    const animate = () => { raf = requestAnimationFrame(animate); controls.update(); renderer.render(scene, camera); };
    animate();
    return () => { disposed = true; cancelAnimationFrame(raf); observer.disconnect(); renderer.domElement.removeEventListener('click', click); controls.dispose(); renderer.dispose(); if (root) disposeTree(root); renderer.domElement.remove(); };
  }, [src, kind]);

  // 注意：3D 宿主 DIV 不放置任何 React 子节点。
  // WebGL canvas 由本组件命令式 append 到宿主 DIV，若该 DIV 同时承载 React 子节点，
  // React 在卸载/更新其子节点时会清空容器（textContent = ''），把 canvas 一并移除。
  return <div style={{ width: '100%', height: '100%', position: 'relative' }}>
    <div ref={host} style={{ width: '100%', height: '100%' }} />
    {(state.loading || state.error) && <div style={{ position: 'absolute', zIndex: 2, top: 12, left: 12, background: '#fff', padding: '8px 12px', borderRadius: 6 }}>{state.error || `模型加载中 ${state.progress}%`}</div>}
  </div>;
}

function disposeTree(root: THREE.Object3D) {
  root.traverse((obj) => {
    if (!(obj instanceof THREE.Mesh)) return;
    obj.geometry.dispose();
    const materials = Array.isArray(obj.material) ? obj.material : [obj.material];
    materials.forEach((mat) => { Object.values(mat).forEach((v) => { if (v instanceof THREE.Texture) v.dispose(); }); mat.dispose(); });
  });
}
