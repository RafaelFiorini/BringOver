import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js';
import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';
import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';
import { Box, Eye, Maximize2, Minimize2, RotateCcw } from 'lucide-react';

interface CameraHotspot {
  id: string;
  label: string;
  position: [number, number, number];
  lookAt: [number, number, number];
}

interface CamerasFile {
  name: string;
  ceilingHeight: number;
  hotspots: CameraHotspot[];
}

interface MaqueteViewer3DProps {
  glbUrl: string;
  camerasUrl: string;
}

/** Converts Blender Z-up [x, y, z] coordinates to Three.js Y-up Vector3 */
function blenderToThree(coords: [number, number, number]): THREE.Vector3 {
  return new THREE.Vector3(coords[0], coords[2], -coords[1]);
}

export function MaqueteViewer3D({ glbUrl, camerasUrl }: MaqueteViewer3DProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const canvasHostRef = useRef<HTMLDivElement | null>(null);
  const [hotspots, setHotspots] = useState<CameraHotspot[]>([]);
  const [activeMode, setActiveMode] = useState<'dollhouse' | string>('dollhouse');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [isFullscreen, setIsFullscreen] = useState(false);

  const cameraRef = useRef<THREE.PerspectiveCamera | null>(null);
  const controlsRef = useRef<OrbitControls | null>(null);
  const animGoalRef = useRef<{
    pos: THREE.Vector3;
    target: THREE.Vector3;
  } | null>(null);
  const defaultDollhouseRef = useRef<{
    pos: THREE.Vector3;
    target: THREE.Vector3;
  }>({
    pos: new THREE.Vector3(8.5, 13.5, 11.5),
    target: new THREE.Vector3(8.5, 0.8, -3.5),
  });

  useEffect(() => {
    fetch(camerasUrl)
      .then((res) => (res.ok ? res.json() : null))
      .then((data: CamerasFile | null) => {
        if (data?.hotspots) {
          setHotspots(data.hotspots);
        }
      })
      .catch(() => {});
  }, [camerasUrl]);

  useEffect(() => {
    const host = canvasHostRef.current;
    if (!host) return;

    const width = host.clientWidth || 800;
    const height = host.clientHeight || 520;

    const scene = new THREE.Scene();
    scene.background = new THREE.Color('#c8e2f8');
    scene.fog = new THREE.Fog('#c8e2f8', 42, 95);

    const camera = new THREE.PerspectiveCamera(50, width / height, 0.1, 160);
    camera.position.copy(defaultDollhouseRef.current.pos);
    cameraRef.current = camera;

    const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' });
    renderer.setSize(width, height);
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.05;
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    host.innerHTML = '';
    host.appendChild(renderer.domElement);

    // Subtle realistic environment reflections for marble, glass and stainless steel
    const pmrem = new THREE.PMREMGenerator(renderer);
    const envTex = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
    scene.environment = envTex;

    const controls = new OrbitControls(camera, renderer.domElement);
    controls.enableDamping = true;
    controls.dampingFactor = 0.08;
    controls.maxPolarAngle = Math.PI * 0.49;
    controls.minDistance = 0.25;
    controls.maxDistance = 36;
    controls.target.copy(defaultDollhouseRef.current.target);
    controlsRef.current = controls;

    const onControlStart = () => {
      animGoalRef.current = null;
    };
    controls.addEventListener('start', onControlStart);

    // Architectural daylight + soft shadows
    const hemiLight = new THREE.HemisphereLight('#f8fafc', '#d6cfc4', 0.85);
    hemiLight.position.set(0, 20, 0);
    scene.add(hemiLight);

    const sunLight = new THREE.DirectionalLight('#fff7e8', 1.65);
    sunLight.position.set(16, 19, 12);
    sunLight.castShadow = true;
    sunLight.shadow.mapSize.width = 2048;
    sunLight.shadow.mapSize.height = 2048;
    sunLight.shadow.camera.near = 1;
    sunLight.shadow.camera.far = 55;
    sunLight.shadow.camera.left = -18;
    sunLight.shadow.camera.right = 18;
    sunLight.shadow.camera.top = 18;
    sunLight.shadow.camera.bottom = -18;
    sunLight.shadow.bias = -0.0005;
    scene.add(sunLight);

    // Warm interior accent lights for depth & cozy architectural feel
    const livingLight = new THREE.PointLight('#fff1d6', 2.4, 14, 1.4);
    livingLight.position.set(11.5, 2.45, -2.5);
    scene.add(livingLight);

    const suiteLight = new THREE.PointLight('#fff1d6', 1.8, 10, 1.4);
    suiteLight.position.set(2.0, 2.45, -5.0);
    scene.add(suiteLight);

    const dormsLight = new THREE.PointLight('#fff1d6', 1.6, 11, 1.4);
    dormsLight.position.set(6.2, 2.45, -4.8);
    scene.add(dormsLight);

    const loader = new GLTFLoader();
    setLoading(true);
    setError(null);

    loader.load(
      glbUrl,
      (gltf) => {
        const root = gltf.scene;
        root.traverse((obj) => {
          if (obj instanceof THREE.Mesh) {
            const isBackdrop = obj.name.startsWith('ViewBackdrop');
            const isGlass = obj.name.startsWith('Glass');

            if (isBackdrop) {
              // FrontSide faces inward toward the apartment: visible through every window/balcony,
              // automatically transparent from behind when orbiting outside in Dollhouse mode!
              const mat = obj.material;
              if (Array.isArray(mat)) {
                mat.forEach((m) => (m.side = THREE.FrontSide));
              } else if (mat) {
                mat.side = THREE.FrontSide;
              }
              obj.castShadow = false;
              obj.receiveShadow = false;
            } else if (isGlass) {
              obj.castShadow = false;
              obj.receiveShadow = false;
            } else {
              obj.castShadow = true;
              obj.receiveShadow = true;
            }
          }
        });
        scene.add(root);

        // Compute apartment bounding box excluding exterior ViewBackdrop planes
        const box = new THREE.Box3();
        root.traverse((obj) => {
          if (obj instanceof THREE.Mesh && !obj.name.startsWith('ViewBackdrop')) {
            box.expandByObject(obj);
          }
        });

        if (!box.isEmpty()) {
          const center = box.getCenter(new THREE.Vector3());
          const size = box.getSize(new THREE.Vector3());
          const maxDim = Math.max(size.x, size.z);
          const pos = new THREE.Vector3(
            center.x - maxDim * 0.12,
            maxDim * 0.68,
            center.z + maxDim * 0.82,
          );
          defaultDollhouseRef.current = { pos, target: new THREE.Vector3(center.x, 0.8, center.z) };
          camera.position.copy(pos);
          controls.target.copy(defaultDollhouseRef.current.target);
          controls.update();
        }
        setLoading(false);
      },
      undefined,
      (err) => {
        console.error('Erro ao carregar maquete GLB:', err);
        setError('Não foi possível carregar o modelo 3D. Tente recarregar a página.');
        setLoading(false);
      },
    );

    let frameId = 0;
    const animate = () => {
      frameId = requestAnimationFrame(animate);
      if (animGoalRef.current) {
        camera.position.lerp(animGoalRef.current.pos, 0.08);
        controls.target.lerp(animGoalRef.current.target, 0.08);
        if (
          camera.position.distanceTo(animGoalRef.current.pos) < 0.04 &&
          controls.target.distanceTo(animGoalRef.current.target) < 0.04
        ) {
          camera.position.copy(animGoalRef.current.pos);
          controls.target.copy(animGoalRef.current.target);
          animGoalRef.current = null;
        }
      }
      controls.update();
      renderer.render(scene, camera);
    };
    animate();

    const resizeObserver = new ResizeObserver(() => {
      if (!host) return;
      const w = host.clientWidth;
      const h = host.clientHeight;
      if (w > 0 && h > 0) {
        camera.aspect = w / h;
        camera.updateProjectionMatrix();
        renderer.setSize(w, h);
      }
    });
    resizeObserver.observe(host);

    return () => {
      cancelAnimationFrame(frameId);
      resizeObserver.disconnect();
      controls.removeEventListener('start', onControlStart);
      controls.dispose();
      envTex.dispose();
      pmrem.dispose();
      renderer.dispose();
    };
  }, [glbUrl]);

  const goDollhouse = () => {
    setActiveMode('dollhouse');
    if (controlsRef.current) {
      controlsRef.current.maxPolarAngle = Math.PI * 0.49;
      controlsRef.current.minDistance = 1.5;
    }
    animGoalRef.current = {
      pos: defaultDollhouseRef.current.pos.clone(),
      target: defaultDollhouseRef.current.target.clone(),
    };
  };

  const goToHotspot = (hs: CameraHotspot) => {
    setActiveMode(hs.id);
    const eyePos = blenderToThree(hs.position);
    const rawLook = blenderToThree(hs.lookAt);
    const dir = rawLook.clone().sub(eyePos).normalize();
    const orbitTarget = eyePos.clone().add(dir.multiplyScalar(0.45));

    if (controlsRef.current) {
      controlsRef.current.maxPolarAngle = Math.PI * 0.82;
      controlsRef.current.minDistance = 0.1;
    }
    animGoalRef.current = {
      pos: eyePos,
      target: orbitTarget,
    };
  };

  const toggleFullscreen = () => {
    const el = containerRef.current;
    if (!el) return;
    if (!document.fullscreenElement) {
      el.requestFullscreen?.().then(() => setIsFullscreen(true)).catch(() => {});
    } else {
      document.exitFullscreen?.().then(() => setIsFullscreen(false)).catch(() => {});
    }
  };

  return (
    <div
      ref={containerRef}
      className="relative w-full overflow-hidden rounded-2xl border border-slate-200 bg-sky-100 shadow-xl"
    >
      {/* Top bar */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200/80 bg-white/95 px-4 py-3 backdrop-blur">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={goDollhouse}
            className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
              activeMode === 'dollhouse'
                ? 'bg-slate-900 text-white shadow-sm'
                : 'bg-slate-100 text-slate-700 hover:bg-slate-200'
            }`}
          >
            <Box className="h-3.5 w-3.5" />
            Visão Maquete 3D
          </button>
          <span className="hidden text-xs text-slate-500 sm:inline">
            Arraste para girar • Pinça ou scroll para zoom
          </span>
        </div>

        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={goDollhouse}
            title="Resetar câmera"
            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            <span className="hidden sm:inline">Resetar</span>
          </button>
          <button
            type="button"
            onClick={toggleFullscreen}
            title="Tela cheia"
            className="inline-flex items-center gap-1 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
          >
            {isFullscreen ? <Minimize2 className="h-3.5 w-3.5" /> : <Maximize2 className="h-3.5 w-3.5" />}
            <span className="hidden sm:inline">{isFullscreen ? 'Sair' : 'Tela cheia'}</span>
          </button>
        </div>
      </div>

      {/* 3D Canvas */}
      <div className="relative h-[420px] w-full sm:h-[520px] lg:h-[580px]">
        <div ref={canvasHostRef} className="h-full w-full cursor-grab active:cursor-grabbing" />

        {loading && (
          <div className="absolute inset-0 flex flex-col items-center justify-center bg-sky-50/90 backdrop-blur-sm">
            <div className="h-10 w-10 animate-spin rounded-full border-4 border-sky-600 border-t-transparent" />
            <p className="mt-3 text-sm font-semibold text-slate-700">Carregando maquete 3D interativa...</p>
          </div>
        )}

        {error && (
          <div className="absolute inset-0 flex items-center justify-center bg-white/95 p-6 text-center">
            <p className="text-sm font-medium text-red-600">{error}</p>
          </div>
        )}
      </div>

      {/* Bottom 1st-person room selector */}
      {hotspots.length > 0 && (
        <div className="border-t border-slate-200/80 bg-white/95 px-4 py-3 backdrop-blur">
          <div className="mb-2 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-500">
            <Eye className="h-3.5 w-3.5 text-sky-600" />
            Passeio em 1ª Pessoa — Clique no ambiente para entrar:
          </div>
          <div className="flex flex-wrap gap-2">
            {hotspots.map((hs) => (
              <button
                key={hs.id}
                type="button"
                onClick={() => goToHotspot(hs)}
                className={`rounded-full px-3 py-1.5 text-xs font-semibold transition ${
                  activeMode === hs.id
                    ? 'bg-sky-600 text-white shadow-sm'
                    : 'bg-slate-100 text-slate-700 hover:bg-sky-50 hover:text-sky-700'
                }`}
              >
                {hs.label}
              </button>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
