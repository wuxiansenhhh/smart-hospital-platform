const fs = require('fs');
const path = require('path');
const root = path.resolve(__dirname, '../..');
function readGlb(file) {
  const b = fs.readFileSync(file); const n = b.readUInt32LE(12);
  return JSON.parse(b.subarray(20, 20 + n).toString('utf8'));
}
const campus = readGlb(path.join(root, 'spatial/models/campus/hospital-campus.glb'));
const floor = readGlb(path.join(root, 'spatial/models/clinical-floor-1f/clinical-floor-1f.glb'));
const names = (g) => (g.nodes || []).map((n) => n.name);
const cNames = names(campus); const fNames = names(floor);
const expected = { buildings: Array.from({ length: 7 }, (_, i) => `BLDG-${['OUTPATIENT','INPATIENT','EMERGENCY','MEDICALTECH','ADMIN','LOGISTICS','PHARMACY'][i]}`), rooms: Array.from({ length: 68 }, (_, i) => `ROOM-F1-R${String(i + 1).padStart(2,'0')}`), beds: [], equipment: ['EQUIP-CT-001','EQUIP-MRI-001','EQUIP-DR-001','EQUIP-LIS-001'] };
for (const r of [25,26,27,28]) for (let i=1;i<=2;i++) expected.beds.push(`BED-B${r}-0${i}`);
for (const r of [29,30,31,32]) for (let i=1;i<=4;i++) expected.beds.push(`BED-B${r}-0${i}`);
let failed = false;
for (const [kind, ids] of Object.entries(expected)) {
 const found = ids.filter((id) => (kind === 'buildings' ? cNames : fNames).includes(id));
 console.log(`${kind}: expected=${ids.length} found=${found.length} missing=${ids.length-found.length}`);
 if (found.length !== ids.length || new Set(found).size !== ids.length) failed = true;
}
const nodeByName = new Map((floor.nodes || []).map(n => [n.name,n]));
for (const id of [...expected.rooms,...expected.beds,...expected.equipment]) {
 const node=nodeByName.get(id); if (!node?.extras?.objectId || !node?.extras?.objectType || !node?.extras?.roomId) { console.error('metadata missing:',id); failed=true; }
}
console.log(failed ? 'RESULT: FAIL' : 'RESULT: PASS');
process.exitCode=failed?1:0;
