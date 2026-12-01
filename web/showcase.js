/* SpongeRend — promo animation (Techno-Minecraft trailer style).
   Real Minecraft textures (1.20.1 jar). One continuous story:
   Steve browses the Modrinth panel -> skips slow mods -> installs SpongeRend
   -> world builds around him -> POV look -> camera pulls out -> celebrate. */

window.addEventListener('error', e => {
  const s = document.getElementById('status');
  if (s) s.textContent = 'blad: ' + e.message;
});
const statusEl = document.getElementById('status');

/* ---------- renderer / scene ---------- */
const renderer = new THREE.WebGLRenderer({ antialias: true });
renderer.setPixelRatio(Math.min(devicePixelRatio, 2));
renderer.setSize(innerWidth, innerHeight);
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
document.body.appendChild(renderer.domElement);

const scene = new THREE.Scene();
scene.background = new THREE.Color(0x0b111b);
scene.fog = new THREE.Fog(0x0b111b, 30, 95);

const camera = new THREE.PerspectiveCamera(50, innerWidth / innerHeight, 0.1, 300);

scene.add(new THREE.HemisphereLight(0xcfe3ff, 0x1a2530, 0.75));
const sun = new THREE.DirectionalLight(0xffe9c4, 1.9);
sun.position.set(12, 18, 8);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
sun.shadow.camera.left = sun.shadow.camera.bottom = -30;
sun.shadow.camera.right = sun.shadow.camera.top = 30;
sun.shadow.bias = -0.0004;
scene.add(sun);
const rim = new THREE.DirectionalLight(0x22d3ee, 0.5);
rim.position.set(-10, 6, -8);
scene.add(rim);

/* ---------- helpers ---------- */
const R = (() => { let s = 1234567; return () => (s = (s * 16807) % 2147483647) / 2147483647; })();
const clamp01 = t => Math.min(1, Math.max(0, t));
const easeInOut = t => t < .5 ? 4*t*t*t : 1 - Math.pow(-2*t + 2, 3) / 2;
const easeOut = t => 1 - Math.pow(1 - t, 3);
const easeOutBack = t => 1 + 2.7 * Math.pow(t - 1, 3) + 1.7 * Math.pow(t - 1, 2);
const lerp = (a, b, t) => a + (b - a) * t;

function loadTex(url, repeat) {
  const t = new THREE.TextureLoader().load(url);
  t.magFilter = THREE.NearestFilter;
  t.minFilter = THREE.NearestFilter;
  t.colorSpace = THREE.SRGBColorSpace;
  if (repeat) { t.wrapS = t.wrapT = THREE.RepeatWrapping; }
  return t;
}
const MT = {
  grassTop: loadTex(SR_TEX.grass_block_top),
  grassSide: loadTex(SR_TEX.grass_block_side),
  dirt: loadTex(SR_TEX.dirt),
  log: loadTex(SR_TEX.oak_log),
  logTop: loadTex(SR_TEX.oak_log_top),
  leaves: loadTex(SR_TEX.oak_leaves),
  stone: loadTex(SR_TEX.stone),
  cobble: loadTex(SR_TEX.cobblestone),
  skin: loadTex(SR_TEX.steve),
};
const M = (t, r = .95) => new THREE.MeshStandardMaterial({ map: t, roughness: r });

/* ---------- Steve (real 64x64 wide skin UVs) ---------- */
const SKIN = {
  head: { px: [0,8,8,16], nx: [16,8,24,16], py: [8,0,16,8], ny: [16,0,24,8], pz: [8,8,16,16], nz: [24,8,32,16] },
  body: { px: [16,20,20,32], nx: [28,20,32,32], py: [28,16,36,20], ny: [36,16,44,20], pz: [20,20,28,32], nz: [32,20,40,32] },
  arm:  { px: [40,20,44,32], nx: [48,20,52,32], py: [44,16,48,20], ny: [48,16,52,20], pz: [44,20,48,32], nz: [52,20,56,32] },
  leg:  { px: [0,20,4,32],  nx: [8,20,12,32],  py: [4,16,8,20],  ny: [8,16,12,20],  pz: [4,20,8,32],  nz: [12,20,16,32] },
};
function applyBoxUV(geo, r) {
  const uv = geo.attributes.uv;
  const order = ['px','nx','py','ny','pz','nz'];
  for (let f = 0; f < 6; f++) {
    const [x1,y1,x2,y2] = r[order[f]];
    for (let i = 0; i < 4; i++) {
      const idx = f*4 + i;
      const u = uv.getX(idx), v = uv.getY(idx);
      uv.setXY(idx, (x1 + u*(x2-x1))/64, 1 - (y1 + (1-v)*(y2-y1))/64);
    }
  }
  uv.needsUpdate = true;
}
const steve = new THREE.Group();
const P = {};
function part(w, h, d, region, x, y, z, pivotY) {
  const geo = new THREE.BoxGeometry(w, h, d);
  applyBoxUV(geo, region);
  const mesh = new THREE.Mesh(geo, new THREE.MeshStandardMaterial({ map: MT.skin, roughness: .92 }));
  mesh.castShadow = true;
  if (pivotY === null) { mesh.position.set(x, y, z); steve.add(mesh); return { mesh, pivot: null }; }
  const pivot = new THREE.Group();
  pivot.position.set(x, pivotY, 0);
  mesh.position.set(0, y - pivotY, 0);
  pivot.add(mesh);
  steve.add(pivot);
  return { mesh, pivot };
}
part(0.5, 0.75, 0.25, SKIN.body, 0, 1.125, 0, null);
P.head = part(0.5, 0.5, 0.5, SKIN.head, 0, 1.75, 0, null).mesh;
P.armRP = part(0.25, 0.75, 0.25, SKIN.arm, 0.375, 1.12, 0, 1.4).pivot;
P.armLP = part(0.25, 0.75, 0.25, SKIN.arm, -0.375, 1.12, 0, 1.4).pivot;
P.legRP = part(0.25, 0.75, 0.25, SKIN.leg, 0.125, 0.375, 0, 0.75).pivot;
P.legLP = part(0.25, 0.75, 0.25, SKIN.leg, -0.125, 0.375, 0, 0.75).pivot;
steve.position.set(-0.6, 0, 0);
steve.rotation.y = 0.45;
scene.add(steve);

/* ---------- Modrinth app panel ---------- */
const panelCanvas = document.createElement('canvas');
panelCanvas.width = 1024; panelCanvas.height = 640;
const pc = panelCanvas.getContext('2d');
const panelTex = new THREE.CanvasTexture(panelCanvas);
panelTex.colorSpace = THREE.SRGBColorSpace;

const MODS = [
  { name: 'OptiFine',      desc: 'klasyk, ale wolny',          icon: '#7c5cff', tag: 'SKIP' },
  { name: 'Sodium 0.6',    desc: 'stary build, brak 26.2',     icon: '#38bdf8', tag: 'SKIP' },
  { name: 'ShadersPack',   desc: 'piękne, ale 22 fps',         icon: '#f472b6', tag: 'SKIP' },
  { name: 'FancyLeaves',   desc: 'ładne liście, zero fps',     icon: '#4ade80', tag: 'SKIP' },
  { name: 'SpongeRend',    desc: 'Rust core · adaptive FPS',   icon: '#fde047', tag: 'INSTALL', ours: true },
];
let panelScroll = 0, panelState = 'browse', installP = 0;
function roundRect(ctx, x, y, w, h, r) {
  ctx.beginPath(); ctx.moveTo(x+r, y);
  ctx.arcTo(x+w, y, x+w, y+h, r); ctx.arcTo(x+w, y+h, x, y+h, r);
  ctx.arcTo(x, y+h, x, y, r); ctx.arcTo(x, y, x+w, y, r); ctx.closePath();
}
function drawPanel(now) {
  const W = panelCanvas.width, H = panelCanvas.height;
  pc.fillStyle = '#0f1115'; pc.fillRect(0, 0, W, H);
  pc.fillStyle = '#171a21'; pc.fillRect(0, 0, W, 74);
  pc.fillStyle = '#00af5c'; pc.beginPath(); pc.arc(48, 37, 15, 0, Math.PI*2); pc.fill();
  pc.fillStyle = '#fff'; pc.font = 'bold 30px "Segoe UI", sans-serif'; pc.textAlign = 'left';
  pc.fillText('Modrinth', 76, 48);
  pc.fillStyle = '#232833'; roundRect(pc, 300, 18, 560, 40, 10); pc.fill();
  pc.fillStyle = '#6b7482'; pc.font = '21px "Segoe UI", sans-serif';
  pc.fillText('Szukaj modów…', 320, 45);
  pc.fillStyle = '#fde047'; pc.textAlign = 'right';
  pc.fillText('SpongeRend', W - 40, 45);
  pc.textAlign = 'left';

  pc.save();
  pc.beginPath(); pc.rect(0, 74, W, H - 120); pc.clip();
  const cardH = 164, gap = 16;
  const t = now / 1000;
  for (let i = 0; i < MODS.length; i++) {
    const m = MODS[i];
    const y = 96 + i * (cardH + gap) - panelScroll;
    if (y < 50 || y > H + cardH) continue;
    pc.fillStyle = m.ours ? '#1c1a10' : '#171a21';
    roundRect(pc, 42, y, W - 84, cardH, 16); pc.fill();
    if (m.ours) {
      const glow = 0.45 + 0.55 * Math.sin(t * 2.2);
      pc.strokeStyle = `rgba(253,224,71,${0.35 + glow * 0.65})`;
      pc.lineWidth = 5; roundRect(pc, 42, y, W - 84, cardH, 16); pc.stroke();
    }
    pc.fillStyle = m.icon;
    roundRect(pc, 64, y + 22, 120, 120, 14); pc.fill();
    if (m.ours) {
      pc.fillStyle = '#0a0e14'; pc.font = 'bold 34px "Segoe UI", sans-serif';
      pc.textAlign = 'center'; pc.fillText('SR', 124, y + 94); pc.textAlign = 'left';
    }
    pc.fillStyle = '#fff'; pc.font = 'bold 32px "Segoe UI", sans-serif';
    pc.fillText(m.name, 208, y + 56);
    pc.fillStyle = '#8b949e'; pc.font = '22px "Segoe UI", sans-serif';
    pc.fillText(m.desc, 208, y + 92);

    const skipped = m.tag === 'SKIP' && panelScroll > i * (cardH + gap) - 40;
    if (skipped) {
      const age = Math.min(1, (panelScroll - (i * (cardH + gap) - 40)) / 120);
      const sc = 0.6 + 0.4 * easeOutBack(clamp01(age));
      pc.save();
      pc.translate(W - 168, y + 62);
      pc.scale(sc, sc);
      pc.fillStyle = '#7f1d1d'; roundRect(pc, -84, -28, 168, 56, 10); pc.fill();
      pc.fillStyle = '#fecaca'; pc.font = 'bold 28px "Segoe UI", sans-serif';
      pc.textAlign = 'center'; pc.fillText('SKIPPED', 0, 10);
      pc.restore();
    }
    if (m.ours && panelState !== 'browse') {
      pc.fillStyle = '#123a22'; roundRect(pc, W - 330, y + 34, 240, 64, 12); pc.fill();
      pc.fillStyle = '#4ade80'; pc.font = 'bold 26px "Segoe UI", sans-serif';
      pc.textAlign = 'center';
      pc.fillText(panelState === 'picked' ? 'KLIK' : panelState === 'installing' ? 'INSTALUJĘ' : 'GOTOWE ✓', W - 210, y + 74);
      pc.textAlign = 'left';
    }
    if (m.ours && panelState === 'installing') {
      pc.fillStyle = '#22303f'; roundRect(pc, 208, y + 112, 460, 24, 12); pc.fill();
      const shimmer = 0.75 + 0.25 * Math.sin(t * 6);
      pc.fillStyle = `rgba(74,222,128,${shimmer})`;
      roundRect(pc, 208, y + 112, 460 * installP, 24, 12); pc.fill();
    }
  }
  pc.restore();
  pc.fillStyle = '#171a21'; pc.fillRect(0, H - 46, W, 46);
  pc.fillStyle = '#8b949e'; pc.font = '21px "Segoe UI", sans-serif';
  pc.fillText(
    panelState === 'browse' ? 'Przeglądaj mody — pomijaj wolne' :
    panelState === 'picked' ? 'SpongeRend wybrany — kliknij, aby zainstalować' :
    panelState === 'installing' ? `Instalowanie rdzenia Rust… ${Math.round(installP * 100)}%` :
    'Zainstalowano ✓ — generowanie świata', 42, H - 15);
  panelTex.needsUpdate = true;
}

const panelGroup = new THREE.Group();
const screenMesh = new THREE.Mesh(
  new THREE.PlaneGeometry(2.2, 1.38),
  new THREE.MeshBasicMaterial({ map: panelTex, toneMapped: false })
);
panelGroup.add(screenMesh);
const frame = new THREE.Mesh(
  new THREE.BoxGeometry(2.36, 1.54, 0.07),
  new THREE.MeshStandardMaterial({ color: 0x14171d, roughness: .55, metalness: .35 })
);
frame.position.z = -0.045;
panelGroup.add(frame);
const panelEdge = new THREE.Mesh(
  new THREE.PlaneGeometry(2.2, 1.38),
  new THREE.MeshBasicMaterial({ color: 0x22d3ee, transparent: true, opacity: .0, blending: THREE.AdditiveBlending })
);
panelEdge.position.z = 0.002;
panelGroup.add(panelEdge);
// stand
const stand = new THREE.Mesh(new THREE.CylinderGeometry(0.05, 0.05, 1.2, 8),
  new THREE.MeshStandardMaterial({ color: 0x2a3441, metalness: .6, roughness: .3 }));
stand.position.y = -1.1;
panelGroup.add(stand);
panelGroup.position.set(1.35, 1.55, 1.35);
panelGroup.rotation.y = -0.55;
panelGroup.rotation.x = -0.03;
scene.add(panelGroup);

/* ---------- world: instanced real-texture blocks ---------- */
const WORLD_N = 2600;
function mkInstanced(mats, count) {
  const m = new THREE.InstancedMesh(new THREE.BoxGeometry(1, 1, 1), mats, count);
  m.castShadow = m.receiveShadow = true;
  m.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
  m.frustumCulled = false;
  scene.add(m);
  return { mesh: m, count, items: [] };
}
const grassMats = [M(MT.grassSide), M(MT.grassSide), M(MT.grassTop), M(MT.dirt), M(MT.grassSide), M(MT.grassSide)];
const groundTop = mkInstanced(grassMats, 800);
const groundFill = mkInstanced([M(MT.dirt), M(MT.dirt), M(MT.dirt), M(MT.dirt), M(MT.dirt), M(MT.dirt)], 800);
const logs = mkInstanced([M(MT.log), M(MT.log), M(MT.logTop), M(MT.logTop), M(MT.log), M(MT.log)], 200);
const leaves = mkInstanced(M(MT.leaves), 520);
const rocks = mkInstanced(M(MT.cobble), 80);
const flowers = new THREE.Group();

const dummy = new THREE.Object3D();
const plan = [];
const noise2 = (x, z) => Math.sin(x * 0.38 + 1.7) * Math.cos(z * 0.31 + 0.4)
  + Math.sin(x * 0.13 - z * 0.17) * 1.2;
for (let x = -14; x <= 14; x++) {
  for (let z = -14; z <= 14; z++) {
    const r = Math.hypot(x, z);
    if (r < 2.4 || r > 15) continue;
    const hgt = Math.max(1, Math.min(4, Math.round(2 + noise2(x, z) + (R() - .5) * 1.2)));
    const delay = Math.min(1, Math.max(0, (r - 2.4) / 12.6));
    plan.push({ kind: 'top', x, y: hgt - 0.5, z, delay });
    for (let h = 0; h < hgt - 1; h++)
      plan.push({ kind: 'fill', x, y: h - 0.5, z, delay: delay + h * 0.02 });
    if (R() < 0.06 && r > 4) {
      const trunk = 3;
      for (let t = 0; t < trunk; t++) plan.push({ kind: 'log', x, y: hgt - 0.5 + 1 + t, z, delay: delay + 0.07 });
      for (let dx = -1; dx <= 1; dx++) for (let dz = -1; dz <= 1; dz++) for (let dy = 0; dy <= 1; dy++)
        if (Math.abs(dx) + Math.abs(dz) + dy <= 2)
          plan.push({ kind: 'leaf', x: x+dx, y: hgt + 3.5 + dy, z: z+dz, delay: delay + 0.12 });
    } else if (R() < 0.05) {
      plan.push({ kind: 'rock', x: x + 0.3, y: hgt - 0.8, z: z + 0.25, delay: delay + 0.04 });
    }
  }
}
const buckets = { top: groundTop, fill: groundFill, log: logs, leaf: leaves, rock: rocks };
plan.forEach(item => {
  const b = buckets[item.kind];
  if (b && b.items.length < b.count) b.items.push(item);
});

/* clouds */
const clouds = new THREE.Group();
const cloudMat = new THREE.MeshStandardMaterial({ color: 0xe8eef7, roughness: 1, transparent: true, opacity: .92 });
for (let i = 0; i < 10; i++) {
  const cl = new THREE.Group();
  const n = 2 + Math.floor(R() * 3);
  for (let b = 0; b < n; b++) {
    const block = new THREE.Mesh(new THREE.BoxGeometry(3 + R() * 3, 0.6, 2 + R() * 2), cloudMat);
    block.position.set((R() - .5) * 4, (R() - .5) * 0.4, (R() - .5) * 3);
    cl.add(block);
  }
  cl.position.set((R() - .5) * 60, 14 + R() * 4, (R() - .5) * 60);
  cl.userData.speed = 0.2 + R() * 0.4;
  clouds.add(cl);
}
clouds.traverse(o => { if (o.isMesh) o.castShadow = false; });
scene.add(clouds);

function layoutWorld(progress) {
  for (const key of Object.keys(buckets)) {
    const b = buckets[key];
    for (let i = 0; i < b.count; i++) {
      const item = b.items[i];
      if (!item) { dummy.position.set(0, -60, 0); dummy.scale.setScalar(0.001); dummy.updateMatrix(); b.mesh.setMatrixAt(i, dummy.matrix); continue; }
      const t = clamp01((progress - item.delay) / 0.3);
      dummy.position.set(item.x, item.y, item.z);
      dummy.scale.setScalar(t > 0 ? Math.max(0.001, easeOutBack(t)) : 0.001);
      dummy.updateMatrix();
      b.mesh.setMatrixAt(i, dummy.matrix);
    }
    b.mesh.instanceMatrix.needsUpdate = true;
  }
}
layoutWorld(0);

/* ---------- gold burst on install ---------- */
const BURST_N = 140;
const burst = new THREE.InstancedMesh(
  new THREE.BoxGeometry(0.08, 0.08, 0.08),
  new THREE.MeshBasicMaterial({ color: 0xfde047 }), BURST_N);
burst.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
burst.frustumCulled = false;
scene.add(burst);
const burstData = Array.from({ length: BURST_N }, () => ({
  pos: new THREE.Vector3(), vel: new THREE.Vector3(), life: 0
}));
let burstOn = false;
function burstTick(dt) {
  if (!burstOn) {
    burstOn = true;
    burstData.forEach(b => {
      b.pos.set(1.35, 1.55, 1.35);
      b.vel.set((R() - .5) * 6, (R() - .5) * 6, (R() - .5) * 6).addScaledVector(new THREE.Vector3(-0.6 - 1.35, 1.1 - 1.55, 0 - 1.35).normalize(), 3 + R() * 3);
      b.life = 0.8 + R() * 0.8;
    });
  }
  for (let i = 0; i < BURST_N; i++) {
    const b = burstData[i];
    b.life -= dt;
    b.pos.addScaledVector(b.vel, dt);
    b.vel.y -= 6 * dt;
    dummy.position.copy(b.pos);
    dummy.scale.setScalar(b.life > 0 ? 1 : 0.001);
    dummy.rotation.set(b.pos.x, b.pos.y, 0);
    dummy.updateMatrix();
    burst.setMatrixAt(i, dummy.matrix);
  }
  burst.instanceMatrix.needsUpdate = true;
}

/* ---------- confetti (celebration) ---------- */
const CONF_N = 260;
const confetti = new THREE.InstancedMesh(new THREE.PlaneGeometry(0.13, 0.13),
  new THREE.MeshBasicMaterial({ side: THREE.DoubleSide, transparent: true, opacity: .95 }), CONF_N);
confetti.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
confetti.frustumCulled = false;
scene.add(confetti);
const confData = Array.from({ length: CONF_N }, () => ({
  pos: new THREE.Vector3(), vel: new THREE.Vector3(), rot: new THREE.Euler(),
  rvel: new THREE.Vector3((R()-.5)*6, (R()-.5)*6, (R()-.5)*6),
  color: [0xfde047, 0x22d3ee, 0x4ade80, 0xf472b6, 0xffffff][Math.floor(R()*5)]
}));
const confColor = new THREE.Color();
let confettiOn = false;
function confettiTick(dt) {
  if (!confettiOn) {
    confettiOn = true;
    confData.forEach(c => {
      c.pos.set(steve.position.x + (R()-.5)*4, 3.5 + R()*2, steve.position.z + (R()-.5)*4);
      c.vel.set((R()-.5)*2, -1.4 - R()*1.6, (R()-.5)*2);
    });
  }
  for (let i = 0; i < CONF_N; i++) {
    const c = confData[i];
    c.pos.addScaledVector(c.vel, dt);
    c.rot.x += c.rvel.x*dt; c.rot.y += c.rvel.y*dt; c.rot.z += c.rvel.z*dt;
    if (c.pos.y < 0.05) c.pos.y = 3.5 + R()*1.5;
    dummy.position.copy(c.pos); dummy.rotation.copy(c.rot); dummy.scale.setScalar(1); dummy.updateMatrix();
    confetti.setMatrixAt(i, dummy.matrix);
    confColor.setHex(c.color); confetti.setColorAt(i, confColor);
  }
  confetti.instanceMatrix.needsUpdate = true;
  if (confetti.instanceColor) confetti.instanceColor.needsUpdate = true;
}

/* ---------- floating FPS badge ---------- */
function makeSprite(text, bg, fg, size) {
  const c = document.createElement('canvas');
  const ctx = c.getContext('2d');
  const f = 'bold 46px "Segoe UI", sans-serif';
  ctx.font = f;
  const w = ctx.measureText(text).width + 44;
  c.width = Math.ceil(w); c.height = 84;
  ctx.font = f;
  ctx.textAlign = 'center'; ctx.textBaseline = 'middle';
  if (bg) { ctx.fillStyle = bg; roundRect(ctx, 0, 0, c.width, c.height, 18); ctx.fill(); }
  ctx.fillStyle = fg;
  ctx.shadowColor = '#0009'; ctx.shadowBlur = 6;
  ctx.fillText(text, c.width/2, c.height/2 + 2);
  const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: new THREE.CanvasTexture(c), transparent: true, depthWrite: false }));
  s.scale.set(size * c.width / 84, size, 1);
  return s;
}
const fpsBadge = makeSprite('60 FPS \u2713', '#4ade80', '#0a0e14', 1.0);
fpsBadge.visible = false;
scene.add(fpsBadge);

/* ---------- camera rig ---------- */
const camPos = new THREE.Vector3(6, 3.2, 7);
const camLook = new THREE.Vector3(0.6, 1.5, 1);
const camPosT = new THREE.Vector3(), camLookT = new THREE.Vector3();
const orbit = { az: 0, pol: 0, dist: 1, tAz: 0, tPol: 0, tDist: 1 };
{
  let down = false, lx = 0, ly = 0;
  renderer.domElement.addEventListener('pointerdown', e => { down = true; lx = e.clientX; ly = e.clientY; });
  addEventListener('pointerup', () => down = false);
  addEventListener('pointermove', e => {
    if (!down) return;
    orbit.tAz -= (e.clientX - lx) * 0.004;
    orbit.tPol += (e.clientY - ly) * 0.003;
    orbit.tPol = Math.max(-0.5, Math.min(0.5, orbit.tPol));
    lx = e.clientX; ly = e.clientY;
  });
  renderer.domElement.addEventListener('wheel', e => {
    e.preventDefault();
    orbit.tDist = Math.max(0.6, Math.min(1.8, orbit.tDist * (1 + Math.sign(e.deltaY) * 0.08)));
  }, { passive: false });
}

/* ---------- story / phases ---------- */
const T = { walkIn: 2.6, browse: 4.8, pick: 1.6, install: 3.0, build: 4.2, admire: 5.2, celebrate: 5.0 };
const phases = Object.entries(T);
const total = phases.reduce((a, [, d]) => a + d, 0);

let tGlobal = 0;
let lastPhase = '';
const clock = new THREE.Clock();
const logged = new Set();
const once = (k, fn) => { if (!logged.has(k)) { logged.add(k); fn(); } };

/* per-phase camera shots: [pos, look, easePower] */
const SHOTS = {
  walkIn:   { pos: [7.2, 3.4, 8.2],  look: [0.8, 1.6, 1.2] },
  browse:   { pos: [3.9, 2.3, 4.4],  look: [1.0, 1.55, 1.35] },
  pick:     { pos: [3.0, 2.1, 3.6],  look: [1.2, 1.55, 1.35] },
  install:  { pos: [3.4, 2.2, 4.2],  look: [1.0, 1.6, 1.2] },
  build:    { pos: [12, 9, 15],      look: [0, 1.6, 0] },
  celebrate:{ pos: [5.5, 5.8, 8],    look: [0, 1.7, 0] },
};
function phaseShots(phase, p) {
  const s = SHOTS[phase];
  camPosT.set(...s.pos);
  camLookT.set(...s.look);
  if (phase === 'walkIn') {
    // slow push-in
    camPosT.lerp(new THREE.Vector3(6.2, 3.0, 7.2), easeInOut(p) * 0.35);
  }
  if (phase === 'browse') {
    // gentle dolly-in over the shoulder
    camPosT.x = lerp(s.pos[0], 3.2, easeInOut(p) * 0.5);
    camPosT.z = lerp(s.pos[2], 3.5, easeInOut(p) * 0.5);
  }
  if (phase === 'build') {
    // arc while the world rises
    const a = easeInOut(p);
    camPosT.x = lerp(12, 8.5, a);
    camPosT.z = lerp(15, 11, a);
    camPosT.y = lerp(9, 6.8, a);
  }
  return { pos: camPosT, look: camLookT };
}

function reset() {
  logged.clear();
  panelScroll = 0; panelState = 'browse'; installP = 0;
  panelGroup.visible = true;
  layoutWorld(0);
  burstOn = false; confettiOn = false;
  fpsBadge.visible = false;
  steve.position.set(-0.6, 0, 0);
}

function armsUp(a) { P.armLP.rotation.x = -a * 2.2; P.armRP.rotation.x = -a * 2.2; }
function idle(t) {
  steve.position.y = Math.sin(t * 1.6) * 0.015;
  P.armLP.rotation.x = -Math.sin(t * 1.6) * 0.04;
  P.armRP.rotation.x = Math.sin(t * 1.6) * 0.04;
  P.legLP.rotation.x = P.legRP.rotation.x = 0;
}
function walk(t) {
  const s = Math.sin(t * 8) * 0.5;
  P.armLP.rotation.x = s; P.armRP.rotation.x = -s;
  P.legLP.rotation.x = -s; P.legRP.rotation.x = s;
}

function animate() {
  requestAnimationFrame(animate);
  const dt = Math.min(clock.getDelta(), 0.05);
  tGlobal += dt;
  const now = performance.now();
  let t = tGlobal;
  let acc = 0, phase = 'walkIn', pt = 0;
  for (const [name, dur] of phases) {
    if (t < acc + dur) { phase = name; pt = t - acc; break; }
    acc += dur;
  }
  if (t >= total) { reset(); tGlobal = 0; phase = 'walkIn'; pt = 0; }
  const p = pt / T[phase];

  if (phase !== lastPhase) {
    lastPhase = phase;
    if (phase === 'build' || phase === 'celebrate') {
      const s0 = SHOTS[phase];
      camPos.set(...(phase === 'build' ? [12, 9, 15] : [5.5, 5.8, 8]));
      camLook.set(...s0.look);
    }
    if (phase !== 'admire') panelGroup.visible = true;
  }

  if (phase !== 'admire') steve.visible = true;

  /* --- performance --- */
  if (phase === 'walkIn') {
    statusEl.innerHTML = 'Steve odpala <b>aplikację Modrinth</b>…';
    const w = easeInOut(p);
    steve.position.set(lerp(-5.5, -0.6, w), 0, lerp(-2.2, 0, w));
    steve.rotation.y = lerp(-1.1, 0.45, w);
    walk(now / 1000);
    P.head.rotation.y = 0;
  }

  if (phase === 'browse') {
    statusEl.innerHTML = 'Przegląda mody… <b>pomija wolne</b>';
    steve.position.set(-0.6, 0, 0);
    steve.rotation.y = 0.45;
    idle(now / 1000);
    panelScroll = easeInOut(p) * (MODS.length - 1) * 180;
    drawPanel(now);
    P.head.rotation.y = -0.35 + Math.sin(now / 900) * 0.06;
    // tapping swipe every couple of seconds
    const tap = Math.max(0, Math.sin(now / 700));
    P.armRP.rotation.x = -0.9 * Math.pow(tap, 4);
  }

  if (phase === 'pick') {
    statusEl.innerHTML = 'Znajduje <b>SpongeRend</b> ⚡';
    panelState = 'picked';
    drawPanel(now);
    const s = Math.sin(p * Math.PI);
    P.armRP.rotation.x = -1.5 * s;         // pointing hand
    P.head.rotation.y = -0.35;
    once('pick', () => { /* flash edge */ });
    panelEdge.material.opacity = Math.sin(p * Math.PI) * 0.9;
  }

  if (phase === 'install') {
    statusEl.innerHTML = 'Instaluje <b>SpongeRend</b>… rdzeń w Rust';
    panelState = 'installing';
    installP = easeOut(p);
    drawPanel(now);
    armsUp(clamp01(p * 2));
    if (p > 0.85) panelState = 'done';
    once('burst', () => { if (p > 0.55) burstTick(dt); });
    if (p > 0.55) burstTick(dt);
  }

  if (phase === 'build') {
    statusEl.innerHTML = 'Świat wyrasta wokół… <b>chunki w Rust</b>';
    panelState = 'done';
    drawPanel(now);
    layoutWorld(easeOut(p));
    idle(now / 1000);
    P.head.rotation.y = Math.sin(now / 1100) * 0.5;
  }

  if (phase === 'admire') {
    statusEl.innerHTML = 'Ogląda swój świat… <b>60 FPS</b>';
    layoutWorld(1);
    P.armLP.rotation.x = P.armRP.rotation.x = 0;
    if (p < 0.5) {
      steve.visible = false;
      panelGroup.visible = false;
      // POV: through Steve's eyes, head sweeps
      const sweep = Math.sin(p * Math.PI * 2) * 1.0;
      P.head.rotation.y = sweep;
      const eye = new THREE.Vector3(steve.position.x, 1.72, steve.position.z);
      const facing = P.head.rotation.y + steve.rotation.y;
      camera.position.set(eye.x, eye.y, eye.z);
      const look = new THREE.Vector3(
        eye.x + Math.sin(facing) * 12,
        1.5 + Math.sin(p * Math.PI * 2) * 0.8,
        eye.z + Math.cos(facing) * 12);
      camera.lookAt(look);
      camPos.copy(camera.position); camLook.copy(look);
    } else {
      steve.visible = true;
      panelGroup.visible = true;
      // fly out
      const k = easeInOut((p - 0.5) / 0.5);
      const from = new THREE.Vector3(steve.position.x, 1.72, steve.position.z);
      const to = new THREE.Vector3(5.5, 4.2, 9.5);
      camera.position.lerpVectors(from, to, k);
      camera.lookAt(0, 1.6, 0);
      camPos.copy(camera.position); camLook.set(0, 1.6, 0);
    }
  }

  if (phase === 'celebrate') {
    statusEl.innerHTML = 'Stabilne <b>60 FPS</b> — pobierz SpongeRend 😎';
    const jump = Math.abs(Math.sin(now / 1000 * 4.4));
    steve.position.y = jump * 0.5;
    armsUp(jump * 0.9);
    P.legLP.rotation.x = P.legRP.rotation.x = -0.35 * jump;
    confettiTick(dt);
    fpsBadge.visible = true;
    const b = easeOutBack(clamp01(p * 2.2));
    fpsBadge.scale.setScalar(0.9 * Math.max(0.001, b));
    fpsBadge.position.set(0, 2.9 + Math.sin(now / 800) * 0.06, 1.4);
    fpsBadge.material.opacity = Math.min(1, p * 5);
  } else {
    fpsBadge.visible = false;
    confettiOn = false;
  }

  /* --- camera (skip during POV) --- */
  if (phase !== 'admire') {
    const shot = phaseShots(phase, p);
    const damping = phase === 'build' ? 0.35 : 0.8;
    camPos.lerp(shot.pos, 1 - Math.pow(1 - damping, dt * 60));
    camLook.lerp(shot.look, 1 - Math.pow(1 - damping, dt * 60));
    // user orbit offsets
    orbit.az += (orbit.tAz - orbit.az) * (1 - Math.pow(0.0005, dt));
    orbit.pol += (orbit.tPol - orbit.pol) * (1 - Math.pow(0.0005, dt));
    orbit.dist += (orbit.tDist - orbit.dist) * (1 - Math.pow(0.0005, dt));
    const dir = new THREE.Vector3().subVectors(camPos, camLook);
    const sph = new THREE.Spherical().setFromVector3(dir);
    sph.theta += orbit.az;
    sph.phi = Math.max(0.2, Math.min(Math.PI * 0.52, sph.phi + orbit.pol));
    sph.radius *= orbit.dist;
    camera.position.copy(camLook).add(new THREE.Vector3().setFromSpherical(sph));
    camera.lookAt(camLook);
  }

  /* --- ambient life --- */
  clouds.children.forEach(cl => {
    cl.position.x += cl.userData.speed * dt;
    if (cl.position.x > 36) cl.position.x = -36;
  });
  panelEdge.material.opacity *= Math.pow(0.01, dt);
  renderer.render(scene, camera);
}

drawPanel(performance.now());
reset();
animate();
addEventListener('resize', () => {
  camera.aspect = innerWidth / innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(innerWidth, innerHeight);
});
