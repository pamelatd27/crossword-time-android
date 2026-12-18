const fs=require("node:fs"), vm=require("node:vm"), assert=require("node:assert/strict");
function load(html){
 let script=html.match(/<script>\n([\s\S]*?)<\/script>/)[1];
 script=script.replace("startApp(WORDS, DANCES, MOVES);","globalThis.api = {WORDS,newGame,restore,serialize,selectTile,tapCell,recall,submit,useHint,aiTurn,unsolvedCount,canAct,shuffleRack,...(typeof ORIGINAL_CLUE_ART==='undefined'?{}:{ORIGINAL_CLUE_ART,ORIGINAL_CLUE_WORDS,applyCluePresentation})};");
 const ctx=vm.createContext({console}); vm.runInContext(script,ctx); return ctx.api;
}
const {execFileSync}=require("node:child_process");
const path="app/src/main/assets/index.html";
const old=load(execFileSync("git",["show","1d322aea571699e8672937b7d239e818bdcbc422:"+path],{encoding:"utf8"})), cur=load(fs.readFileSync(path,"utf8"));
assert.equal(cur.WORDS.length,10001);
assert.equal(JSON.stringify(old.WORDS),JSON.stringify(cur.WORDS));
const cfgs=["easy","medium","hard","expert"];
const manifest=JSON.parse(fs.readFileSync("docs/self-generated-clue-art.json","utf8"));
const crypto=require("node:crypto");
assert.equal(manifest.artwork.length,141);
assert.equal(Object.keys(cur.ORIGINAL_CLUE_WORDS).length,179);
for(const a of manifest.artwork){
 assert.equal(a.provenance,"self-generated");
 assert.equal(crypto.createHash("sha256").update(cur.ORIGINAL_CLUE_ART[a.id]).digest("hex"),a.sha256_svg_fragment);
 for(const word of a.answers) assert.equal(cur.ORIGINAL_CLUE_WORDS[word],a.id);
}
const entries=cur.WORDS.map(row=>({word:row[0],clue:row[1],pic:row[2],withText:row[4]===1,paired:row[4]===2}));
cur.applyCluePresentation({entries});
assert.equal(entries.filter(e=>e.pic).length,1001);
const legacyRows=cur.WORDS.filter(row=>row[2].startsWith("img:"));
assert.equal(legacyRows.length,168);
for(const row of legacyRows){
 const entry=entries.find(e=>e.word===row[0]);
 assert.equal(entry.pic,"own:"+row[2].slice(4));
 assert.equal(entry.withText,row[4]===1);
 assert.equal(entry.paired,row[4]===2);
}
let boards=0, revised=0, restoredPictures=0;
for(const difficulty of cfgs) for(const mode of ["solo","ai"]) for(const seed of [100,314159,20261218,271828,42,777777]){
 const opts={difficulty,mode,seed,daily:seed===20261218?"20261218":""};
 const prev=old.newGame(old.WORDS,opts), next=cur.newGame(cur.WORDS,opts);
 const shape=g=>JSON.stringify([g.puzzle.cells,g.puzzle.entries.map(e=>[e.word,e.cells]),g.rack,g.locked]);
 assert.equal(shape(prev),shape(next),"layout changed");
 assert.ok(next.puzzle.entries.every(e=>!e.pic.startsWith("img:")));
 for(let i=0;i<prev.puzzle.entries.length;i++){let a=prev.puzzle.entries[i],b=next.puzzle.entries[i]; if(a.clue!==b.clue||a.pic!==b.pic)revised++; if(a.pic.startsWith("img:")){assert.ok(b.pic.startsWith("own:")); restoredPictures++;}}
 const match=next.rack.map((ch,i)=>[i,next.puzzle.cells.findIndex((c,j)=>c.t==="L"&&!next.locked[j]&&ch===c.ch)]).find(x=>x[1]>=0);
 assert.ok(match); assert.ok(cur.selectTile(next,match[0])); cur.tapCell(next,match[1]); assert.equal(Object.keys(next.pending).length,1);
 const pending=cur.serialize(next), restored=cur.restore(cur.WORDS,pending); assert.ok(restored); assert.equal(shape(restored),shape(next)); assert.equal(JSON.stringify(restored.pending),JSON.stringify(next.pending));
 cur.recall(next,match[1]); assert.equal(Object.keys(next.pending).length,0);
 const hint=cur.useHint(next); assert.ok(hint); assert.equal(next.hints,2);
 const legacy=cur.restore(cur.WORDS,old.serialize(prev)); assert.ok(legacy); assert.equal(shape(legacy),shape(prev));
 // score valid letter, and opponent completes a turn with unchanged difficulty limit
 const m=next.rack.map((ch,i)=>[i,next.puzzle.cells.findIndex((c,j)=>c.t==="L"&&!next.locked[j]&&ch===c.ch)]).find(x=>x[1]>=0);
 next.selected=null; cur.selectTile(next,m[0]); cur.tapCell(next,m[1]); const scored=cur.submit(next); assert.ok(scored.correct>=1); assert.ok(scored.points>=1);
 if(mode==="ai"&&!next.over){const ai=cur.aiTurn(next); assert.ok(ai.placed<=({easy:2,medium:4,hard:6,expert:8}[difficulty]));}
 boards++;
}
console.log({boards,revised,restoredPictures,wordCount:cur.WORDS.length,illustratedAnswers:entries.filter(e=>e.pic).length});
