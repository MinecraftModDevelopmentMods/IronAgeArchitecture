// Run explicitly after editing templates. --check compares without writing.
const fs = require('fs');
const path = require('path');
const root = path.resolve(__dirname, '..');
const ns = 'ironagearchitecture';
const assets = `src/main/resources/assets/${ns}`;
const check = process.argv.includes('--check');
const expected = new Map();
expected.set(`${assets}/textures/blocks/snow_frost.png`,require('./snow-frost.cjs')());
const json = (file, value) => expected.set(`${assets}/${file}.json`, JSON.stringify(value, null, 2) + '\n');
const model = (name, value) => json(`models/block/${name}`, value);
const item = (name, parent) => json(`models/item/${name}`, {parent:`${ns}:block/${parent}`});
const state = (name, variants) => json(`blockstates/${name}`, {variants});
const finishes = ['cob','limewashed_cob'];
const woods = ['oak','spruce','birch','jungle','acacia','dark_oak'];
const names = ['Oak','Spruce','Birch','Jungle','Acacia','Dark Oak'];
const facings = {north:0,east:90,south:180,west:270};
const shapes = ['straight','inner_left','inner_right','outer_left','outer_right'];
state('roof_snow',{'normal':{model:`${ns}:roof_snow`}});
model('roof_snow',{parent:'minecraft:block/block',textures:{particle:'minecraft:blocks/snow'},elements:[]});
const lang = {'itemGroup.ironagearchitecture':'Iron Age Architecture',
  'itemGroup.ironagearchitecture.iron_age':'Iron Age',
  'itemGroup.ironagearchitecture.late_medieval_tudor':'Late Medieval & Tudor'};
for(const name of ['roof_frame','roof_frame_covered'])state(name,Object.fromEntries(Array.from({length:6},(_,wood)=>[false,true].map(second=>[`second=${second},wood=${wood}`,{model:`${ns}:roof_frame_mesh`}])).flat()));
model('roof_frame_mesh',{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/beam_oak`,timber:`${ns}:blocks/beam_oak`,thatch:`${ns}:blocks/smart_thatch`,thatch_edge:`${ns}:blocks/smart_thatch_edge`,slate:`${ns}:blocks/slate`,clay:`${ns}:blocks/clay_tile`,cob:`${ns}:blocks/cob`,limewash:`${ns}:blocks/limewashed_cob`,glass:'minecraft:blocks/glass_silver',lead:'minecraft:blocks/iron_block',...Object.fromEntries(woods.map(w=>['wood_'+w,`${ns}:blocks/beam_${w}`]))},elements:[]});
state('roof_window_part',{'normal':{model:`${ns}:roof_frame_mesh`}});
for(const name of ['roof_window'])state(name,Object.fromEntries(['north','south','west','east'].flatMap(facing=>[false,true].flatMap(open=>[false,true].map(powered=>[`facing=${facing},open=${open},powered=${powered}`,{model:`${ns}:roof_frame_mesh`}])))));
json('models/item/roof_clipboard',{parent:'minecraft:item/generated',textures:{layer0:'minecraft:items/map_filled'}});
lang[`item.${ns}.roof_clipboard.name`]=`Architect's Clipboard`;
state('architects_workbench',{'clipboard=false':{model:`${ns}:architects_workbench`},'clipboard=true':{model:`${ns}:architects_workbench_clipboard`}});
const benchFace=texture=>Object.fromEntries(['up','down','north','south','east','west'].map(face=>[face,{texture}]));
model('architects_workbench',{parent:'minecraft:block/block',textures:{particle:'minecraft:blocks/planks_oak',wood:'minecraft:blocks/planks_oak',top:'minecraft:blocks/crafting_table_top',paper:'minecraft:blocks/wool_colored_white'},elements:[
  {from:[0,12,0],to:[16,16,16],faces:{...benchFace('#wood'),up:{texture:'#top'}}},
  ...[[1,1],[12,1],[1,12],[12,12]].map(([x,z])=>({from:[x,0,z],to:[x+3,12,z+3],faces:benchFace('#wood')})),
  {from:[2,16,3],to:[12,16.03125,12],faces:benchFace('#paper')}
]});
const bench=expected.get(`${assets}/models/block/architects_workbench.json`);const withClipboard=JSON.parse(bench);withClipboard.elements.push({from:[2,16.0625,3],to:[12,16.5625,12],faces:benchFace('#wood')},{from:[2.5,16.59375,3.5],to:[11.5,16.625,11.5],faces:benchFace('#paper')});model('architects_workbench_clipboard',withClipboard);
item('architects_workbench','architects_workbench');
lang[`tile.${ns}.architects_workbench.name`]=`Architect's Workbench`;
lang[`hint.${ns}.workbench.place`]='Place on a full timber attic floor. Comes with a clipboard; sneak-use an empty hand to take it.';
lang[`hint.${ns}.workbench.materials`]='Build or repair from the bill; Deconstruct recovers the roof materials.';
lang[`hint.${ns}.roof_timber.use`]=`Supply an architect's workbench to build or repair a roof frame.`;
lang[`hint.${ns}.roof_timber.craft`]='One matching plank above one stick makes two timber units.';
for(let wood=0;wood<6;wood++){
  model(`roof_timber_${wood}`,{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/beam_${woods[wood]}`,timber:`${ns}:blocks/beam_${woods[wood]}`},elements:[{from:[5,0,5],to:[11,16,11],faces:benchFace('#timber')}]});
  item(`roof_timber_${wood}`,`roof_timber_${wood}`);lang[`item.${ns}.roof_timber.${wood}.name`]=`${names[wood]} Roof Timber`;
}
for(const name of ['smart_thatch','smart_thatch_part'])state(name,Object.fromEntries(['north','east','south','west'].flatMap(facing=>[false,true].flatMap(linked=>Array.from({length:56},(_,profile)=>[`facing=${facing},linked=${linked},profile=${profile}`,{model:`${ns}:smart_thatch_mesh`}])))));
model('smart_thatch_mesh',{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/smart_thatch`,surface:`${ns}:blocks/smart_thatch`,edge:`${ns}:blocks/smart_thatch_edge`},elements:[]});
item('smart_thatch','smart_thatch_mesh');
lang[`tile.${ns}.smart_thatch.name`]='Smart Thatch';
lang[`hint.${ns}.smart_thatch.place`]='Build a stepped roof; nearby sections choose slopes, hips, valleys and ridges.';
lang[`hint.${ns}.smart_thatch.space`]='Add a row for overhangs; leave half a block below exposed slopes.';
lang[`hint.${ns}.smart_thatch.craft.auto`]='Three wheat above three sticks make six smart thatch.';
lang[`hint.${ns}.smart_thatch.craft`]='Craft a thatch slope alone for smart thatch; craft smart thatch alone to recover a slope.';
lang[`hint.${ns}.smart_thatch.craft.manual`]='Craft alone to recover one original thatch slope.';
state('smart_cob',{'finish=0':{model:`${ns}:smart_cob_raw_mesh`},'finish=1':{model:`${ns}:smart_cob_limewashed_mesh`}});
for(const [finish,texture] of ['raw','limewashed'].entries()) {
  model(`smart_cob_${texture}_mesh`,{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/smart_cob_${texture}`},elements:[]});
  item(`smart_cob_${finish}`,`smart_cob_${texture}_mesh`);
  lang[`tile.${ns}.smart_cob.${finish}.name`]=finish?'Limewashed Smart Cob':'Smart Cob';
}
lang[`hint.${ns}.smart_cob.place`]='Build a wall outline; cob rounds its corners and stepped curves within the blocks you place.';
lang[`hint.${ns}.smart_cob.craft`]='Four matching cob in a square make four smart cob. Craft one alone to recover cob.';
for (const [key, text] of Object.entries({
  'wall.post':'Shape three matching post panels into a wall pattern.',
  'wall.patterns':'Row: rails; column: studs; diagonal: braces; L: corners.',
  'wall.swap':'Craft alone to swap the paired pattern.',
  'wall.reset':'Three matching pieces in a row return post panels.',
  'wall.corner':'Two shaped corners side by side recover short end posts.',
  'wall.infill':'Full infill + four matching planks makes four post panels.',
  'cut':'Cut a vertical pair; rejoin a horizontal pair.',
  'wash':'Limewash singly, or eight pieces around bone meal.',
  'floor.brackets':'Full floor + one stick makes two matching brackets.',
  'floor.full':'Two full floors vertically make four half floors.',
  'floor.quarter':'Two quarter floors side by side make one half floor.',
  'floor.l':'Craft alone to recover three quarter floors.',
  'bracket.reach':'One full bracket makes two halves; two halves rejoin.',
  'roof.weather':'Exposed roofs gather snow in cold weather. Clear it with a shovel.',
  'roof.ridge':'Cut two slopes vertically for four ridge caps.',
  'roof.slope':'Two ridge caps side by side make one roof slope.',
  'clay.fascia':'Place facing uphill for a timber edge along the low side.',
  'clay.verge':'Face uphill and click the left or right half that projects past the gable.',
  'clay.ridge_end':'Look along the ridge from outside to finish its exposed end.',
  'clay.swap':'Craft alone to swap a clay slope and a full hanging tile panel.',
  'clay.place':'Match the neighbouring wall half, or sneak to choose it yourself.',
  'cob':'Craft alone to make plain wattle and daub.',
  'slab':'Two slabs side by side recover one cob.',
  'wall.short':'Two short walls side by side make one thin wall.',
  'stair':'Four stairs in a square recover three cob.'
})) lang[`hint.${ns}.${key}`] = text;
for (const finish of finishes) {
  const name = finish === 'cob' ? 'Cob' : 'Limewashed Cob';
  model(finish,{parent:'minecraft:block/cube_all',textures:{all:`${ns}:blocks/${finish}`}});
  state(finish,{normal:{model:`${ns}:${finish}`}}); item(finish,finish);
  lang[`tile.${ns}.${finish}.name`] = name;
  for (const [part,parent] of [['slab','half_slab'],['upper_slab','upper_slab'],['stairs','stairs'],['inner_stairs','inner_stairs'],['outer_stairs','outer_stairs']])
    model(`${finish}_${part}`,{parent:`minecraft:block/${parent}`,textures:{bottom:`${ns}:blocks/${finish}`,top:`${ns}:blocks/${finish}`,side:`${ns}:blocks/${finish}`}});
  for (const doubled of [false,true]) {
    const variants = {};
    for (const half of ['bottom','top']) for (const variant of ['false','true'])
      variants[`half=${half},variant=${variant}`] = {model:`${ns}:${doubled ? finish : finish + (half === 'top' ? '_upper_slab' : '_slab')}`};
    state(`${finish}_${doubled ? 'double_slab' : 'slab'}`,variants);
  }
  item(`${finish}_slab`,`${finish}_slab`); lang[`tile.${ns}.${finish}_slab.name`] = name+' Slab';
  const stairs = {};
  for (const [facing,y] of Object.entries({east:0,south:90,west:180,north:270})) for (const half of ['bottom','top']) for (const shape of shapes) {
    let rotation = y + (shape.endsWith('left') ? 270 : 0);
    if (half === 'top' && shape !== 'straight') rotation += 90;
    stairs[`facing=${facing},half=${half},shape=${shape}`] = {model:`${ns}:${finish}_${shape.startsWith('inner') ? 'inner_stairs' : shape.startsWith('outer') ? 'outer_stairs' : 'stairs'}`,x:half==='top'?180:0,y:rotation%360,uvlock:true};
  }
  state(`${finish}_stairs`,stairs); item(`${finish}_stairs`,`${finish}_stairs`);
  lang[`tile.${ns}.${finish}_stairs.name`] = name+' Stairs';
}
model('timber_wall_mesh',{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/limewashed_cob`},elements:[]});
const families=[['timber_frame','Post','Cross Brace'],['timber_rail','Sill Rail','Head Rail'],
  ['timber_stud','Stud','Close Studs'],['timber_brace','Rising Brace','Falling Brace'],['timber_terminal','Corner Post','End Post']];
for (let wood=0;wood<6;wood++) for(const [prefix,first,second] of families) {
  const name=`${prefix}_${woods[wood]}`,variants={};
  for(let panel=0;panel<4;panel++) {
    // Geometry is baked from the shared wall parts and render-only connection mask.
    item(`${name}_${panel}`,'timber_wall_mesh');
    lang[`tile.${ns}.${name}.${panel}.name`]=`${names[wood]} ${panel%2?second:first} with ${panel<2?'Daub':'Limewashed Daub'}`;
    for(const facing of Object.keys(facings)) variants[`facing=${facing},panel=${panel}`]={model:`${ns}:timber_wall_mesh`};
  }
  state(name,variants);
}
const infill={};
for(let panel=0;panel<4;panel++) for(const facing of Object.keys(facings)) infill[`facing=${facing},panel=${panel}`]={model:`${ns}:timber_wall_mesh`};
state('wattle_and_daub',infill);
for(let panel=0;panel<2;panel++) {
  item(`wattle_and_daub_${panel}`,'timber_wall_mesh');
  lang[`tile.${ns}.wattle_and_daub.${panel}.name`]=panel?'Limewashed Wattle and Daub':'Wattle and Daub';
}
const profiles=['thin','short_left','short_right','corner_l','corner_half_left','corner_half_right','corner_quarter'];
for(const profile of profiles) for(const wood of [null,...woods]) for(const [prefix,first,second] of (wood?families:[['wattle_and_daub','Infill','Infill']])) {
  const corner=profile.startsWith('corner_');
  if(corner&&(!wood||prefix!=='timber_terminal')) continue;
  const name=`partial_${profile}_${prefix}${wood?'_'+wood:''}`,variants={};
  for(let panel=0;panel<4;panel++) for(const facing of Object.keys(facings)) variants[`facing=${facing},panel=${panel}`]={model:`${ns}:timber_wall_mesh`};
  state(name,variants);
  if(profile==='short_right'||profile==='corner_half_right') continue;
  const count=!wood||prefix==='timber_terminal'&&!corner?2:4;
  for(let panel=0;panel<count;panel++) {
    item(`${name}_${panel}`,'timber_wall_mesh');
    const finish=count===2?panel:panel>>1;
    const pattern=corner?`${panel%2?'Inside':'Outside'} ${profile==='corner_l'?'L':profile==='corner_quarter'?'Quarter':'Half'} Corner Post`:
      prefix==='timber_terminal'?'End Post':panel%2?second:first;
    lang[`tile.${ns}.${name}.${panel}.name`]=`${wood?names[woods.indexOf(wood)]+' ':''}${profile==='thin'?'Thin':corner?'':'Short'} ${pattern} with ${finish?'Limewashed Daub':'Daub'}`.replace(/\s+/g,' ').trim();
  }
}
for(const wood of woods) {
  for(const shape of ['full','half','quarter','l']) for(const bracket of [null,...Object.keys(facings)]) {
    const name=`jetty_floor_${shape}_${wood}${bracket?'_bracket_'+bracket:''}`,variants={};
    for(let panel=0;panel<4;panel++) for(const facing of Object.keys(facings)) variants[`facing=${facing},panel=${panel}`]={model:`${ns}:timber_wall_mesh`};
    state(name,variants);
    if(!bracket) {
      item(name+'_0','timber_wall_mesh');
      lang[`tile.${ns}.${name}.0.name`]=`${names[woods.indexOf(wood)]} ${shape==='l'?'L-shaped':shape[0].toUpperCase()+shape.slice(1)} Jetty Floor`;
    }
  }
  for(const reach of ['half','full']) {
    const name=`jetty_bracket_${reach}_${wood}`;
    const faces=Object.fromEntries(['down','up','north','south','west','east'].map(face=>[face,{texture:'#wood'}]));
    model(name,{parent:'minecraft:block/block',textures:{wood:`${ns}:blocks/beam_${wood}`,particle:`${ns}:blocks/beam_${wood}`},elements:[
      {from:[2,12,6],to:[14,15,9],faces}, {from:[11,2,6],to:[14,12,9],faces},
      {from:[3,7,6],to:[13,9,9],rotation:{origin:[8,8,8],axis:'z',angle:45},faces}]});
    item(name,name);lang[`item.${ns}.${name}.name`]=`${names[woods.indexOf(wood)]} ${reach==='half'?'Half':'Full'}-reach Jetty Bracket`;
  }
}
for (const [material,label] of [['thatch','Thatch'],['slate','Slate'],['clay_tile','Clay Tile']]) {
  model(`${material}_mesh`,{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/${material}`},elements:[]});
  for (const ridge of [false,true]) {
    const name = `${material}_${ridge?'ridge':'roof'}`, variants = {};
    const mesh = material === 'clay_tile' && ridge ? 'clay_tile_cap_mesh' : `${material}_mesh`;
    if (mesh === 'clay_tile_cap_mesh') model(mesh,{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/clay_tile_cap`},elements:[]});
    for (const facing of Object.keys(facings)) for (const shape of ridge?['single','start','middle','end']:shapes)
      variants[ridge?`ends=${shape},facing=${facing}`:`facing=${facing},shape=${shape}`] = {model:`${ns}:${mesh}`};
    state(name,variants); item(name,mesh);
    lang[`tile.${ns}.${name}.name`] = `${label} ${ridge?'Ridge Cap':'Roof'}`;
  }
}
for (const [part,label] of [['fascia','Fascia'],['verge','Verge'],['ridge_end','Ridge End']]) {
  const name = `clay_tile_${part}`, variants = {};
  const mesh = part === 'ridge_end' ? 'clay_tile_cap_mesh' : 'clay_tile_mesh';
  for (const facing of Object.keys(facings)) {
    if (part === 'fascia') {
      for (let ends=0;ends<4;ends++) for (let fitting=0;fitting<3;fitting++)
        variants[`ends=${ends},facing=${facing},fitting=${fitting}`] = {model:`${ns}:${mesh}`};
    } else for (const right of [false,true])
      variants[`facing=${facing},right=${right}`] = {model:`${ns}:${mesh}`};
  }
  state(name,variants); item(name,mesh);
  if (part === 'fascia') state(name + '_lined',variants);
  lang[`tile.${ns}.${name}.name`] = `Clay Tile ${label}`;
}
model('dark_oak_soffit',{parent:'minecraft:block/block',textures:{wood:'minecraft:blocks/planks_big_oak',particle:'minecraft:blocks/planks_big_oak'},
  elements:[{from:[0,7,1],to:[16,8.25,15],faces:Object.fromEntries(
    ['down','up','north','south','west','east'].map(face=>[face,{texture:'#wood'}]))}]});
item('dark_oak_soffit','dark_oak_soffit');
lang[`item.${ns}.dark_oak_soffit.name`] = 'Dark Oak Soffit';
for(const [woodIndex,wood] of woods.entries()) {
  const mesh=`smart_daub_mesh_${wood}`;
  model(mesh,{parent:'minecraft:block/block',textures:{particle:`${ns}:blocks/limewashed_cob`},elements:[]});
  for(const profile of ['full','thin','corner']) {
    // Full panels 2/3 are packed L footprints. Keep separate corner models for old saves.
    const name=`smart_daub_${profile}_${wood}`,variants={};
    for(const facing of Object.keys(facings)) for(let panel=0;panel<4;panel++)
      variants[`facing=${facing},panel=${panel}`]={model:`${ns}:${mesh}`};
    state(name,variants);
    if(profile==='corner') continue;
    for(let finish=0;finish<2;finish++) {
      item(name+'_'+finish,mesh);
      lang[`tile.${ns}.${name}.${finish}.name`]=`${finish?'Limewashed ':''}${names[woodIndex]} Smart ${profile==='thin'?'Thin ':''}Wattle and Daub`;
    }
  }
}
lang[`hint.${ns}.smart.place`]='Build the wall; its posts, rails and braces follow the facade and openings.';
lang[`hint.${ns}.smart.corner`]='Sneak-use a thin panel on another thin smart wall to form a corner.';
lang[`hint.${ns}.smart.craft`]='Hybrid: matching post panel + stick. Cut and rejoin full and thin panels.';
lang[`hint.${ns}.smart.craft.auto`]='Four matching planks around full daub make four smart full walls.';
const fireplaceParts = {
  hearth:'Hearth', firebox:'Firebox', jamb:'Fireplace Jamb', lintel:'Fireplace Lintel',
  flue:'Chimney Flue', collar:'Clay Roof Collar', pot_cap:'Chimney Pot', slab_cap:'Vented Chimney Cap'
};
for (const [material,label,texture] of [['brick','Brick','brick'],['stone','Stone','stonebrick']]) {
  const mesh = `fireplace_${material}_mesh`;
  model(mesh,{parent:'minecraft:block/block',textures:{particle:`minecraft:blocks/${texture}`},elements:[]});
  for (const [kind,part] of Object.entries(fireplaceParts)) {
    const name = `fireplace_${material}_${kind}`, variants = {};
    for (const facing of Object.keys(facings)) for (const lit of [false,true])
      variants[`facing=${facing},lit=${lit}`] = {model:`${ns}:${mesh}`};
    state(name,variants); item(name,mesh);
    lang[`tile.${ns}.${name}.name`] = `${label} ${part}`;
  }
}
for (const [kind,hint] of Object.entries({
  hearth:'Place beside a matching hearth or firebox for a wider fireplace.',
  firebox:'Light with flint and steel. Sneak and right-click with empty hands to put it out.',
  jamb:'Place beside the opening to frame the fireplace.',
  lintel:'Span the opening with matching lintels.',
  flue:'Stack directly above a firebox. Each column has its own smoke path.',
  collar:'Place facing uphill on a straight clay slope. Stack the flue through it.',
  pot_cap:'Place on top of a flue and leave the mouth clear.',
  slab_cap:'Place on top of a flue and leave a side vent clear.'
})) lang[`hint.${ns}.fireplace.${kind}`] = hint;
model('drain_mesh',{parent:'minecraft:block/block',textures:{particle:'minecraft:blocks/iron_block'}});
for (const [name,label] of [['iron_gutter','Iron Gutter'],['iron_gutter_outlet','Iron Gutter Outlet']]) {
  item(name,'drain_mesh');
  lang[`item.${ns}.${name}.name`] = label;
}
for (const [name,labels] of [
  ['iron_downpipe',['Iron Downpipe']],
  ['iron_downpipe_shoe',['Iron Downpipe Shoe']],
  ['iron_downpipe_offset',['Eave Offset','Half-block Offset','Full-block Outer Elbow','Full-block Inner Elbow']]
]) {
  const variants = {};
  for (const facing of Object.keys(facings)) for (let profile=0;profile<4;profile++)
    variants[`facing=${facing},profile=${profile}`] = {model:`${ns}:drain_mesh`};
  state(name,variants);
  for (const [i,label] of labels.entries()) {
    const suffix = labels.length > 1 ? '_' + i : '';
    item(name + suffix,'drain_mesh');
    lang[`tile.${ns}.${name}${suffix ? '.' + i : ''}.name`] = label;
  }
}
model('clay_tile_hanging',{parent:'minecraft:block/cube_all',textures:{all:`${ns}:blocks/clay_tile`}});
const tileFaces = Object.fromEntries(['down','up','north','south','west','east'].map(face =>
  [face, face === 'south' ? {texture:'#tile'} : {texture:'#tile',cullface:face}]));
model('clay_tile_hanging_thin',{parent:'minecraft:block/block',
  textures:{tile:`${ns}:blocks/clay_tile`,particle:`${ns}:blocks/clay_tile`},
  elements:[{from:[0,0,0],to:[16,16,8],faces:tileFaces}]});
for (const [name,label] of [['clay_tile_hanging','Hanging Clay Tiles'],['clay_tile_hanging_thin','Hanging Clay Tiles (Thin)']]) {
  state(name,Object.fromEntries(Object.entries(facings).map(([facing,y]) =>
    [`facing=${facing}`,{model:`${ns}:${name}`,...(name.endsWith('_thin')&&y?{y}:{})}])));
  item(name,name);
  lang[`tile.${ns}.${name}.name`] = label;
}
model('window_mesh',{parent:'minecraft:block/block',textures:{particle:'minecraft:blocks/glass_silver'}});
for(const [w,wood] of woods.entries()) for(const finish of [0,1]) for(const thin of [false,true]) for(const diamond of [true,false]) for(const right of [false,true]) for(const back of [false,true]) {
  if(back&&!thin) continue;
  const name=`leaded_window_${thin?'thin':'full'}_${finishes[finish]}_${diamond?'diamond':'rectangle'}_${wood}${right?'_right':''}${back?'_back':''}`;
  const variants={};for(const facing of Object.keys(facings)) for(const open of [false,true]) for(const powered of [false,true]) variants[`facing=${facing},open=${open},powered=${powered}`]={model:`${ns}:window_mesh`};
  state(name,variants);
  if(!right&&!back) {item(name,'window_mesh');lang[`tile.${ns}.${name}.name`]=`${finish?'Limewashed ':''}${names[w]} ${diamond?'Diamond':'Rectangular'} Leaded Window${thin?' (Thin)':''}`;}
}
state('open_window_leaf',Object.fromEntries(Object.keys(facings).map(facing=>[`facing=${facing}`,{model:`${ns}:window_mesh`}])));
for(let meta=0;meta<2;meta++) {item(`leaded_pane_${meta}`,'window_mesh');lang[`item.${ns}.leaded_pane.${meta}.name`]=`${meta?'Rectangular':'Diamond'} Leaded Pane`;}
for (const [key,label] of Object.entries({
  'soffit.fit':'Fit under a clay fascia. Sneak and use an empty hand underneath to recover it.',
  'soffit.craft':'Stack two dark oak slabs in the crafting grid to make four soffits.',
  'gutter.fit':'Fit to the outside face of a bare clay fascia. Sneak and use an empty hand to recover it.',
  'gutter.outlet':'Place a downpipe beneath the outlet to carry rain down.',
  'gutter.craft':'Three iron ingots in a row make six gutters. Add an ingot to make an outlet.',
  'pipe.place':'Place against a pipe end to line up. Sneak, face the wall and click to pick the depth.',
  'pipe.craft':'Three iron ingots in a column make six pipes. Add a stick to make an offset.',
  'pipe.offset.0':'Fits under an outlet and brings the pipe back to the wall.',
  'pipe.offset.1':'Fits under an outside pipe and brings it half a block in.',
  'pipe.offset.2':'Place beneath the upper pipe with its side opening toward the wall.',
  'pipe.offset.3':'Place beside the outer elbow, one cell closer to the wall.',
  'pipe.cycle':'Craft alone to switch to the next offset shape.',
  'pipe.shoe':'Craft a downpipe alone. Fit beneath the last pipe to let rain spill out above the ground.'
})) lang[`hint.${ns}.${key}`] = label;
lang[`hint.${ns}.window.use`]='Right-click to open the casement; redstone operates the whole column.';
lang[`hint.${ns}.window.place`]='Stack to share a hinge; sneak to choose a different alignment.';
lang[`hint.${ns}.window.glaze`]='Craft alone to swap leading. Shape the wall before glazing.';
lang[`hint.${ns}.pane.use`]='Add to a matching post panel; craft alone to swap leading.';
lang[`message.${ns}.window.blocked`]='There is not enough clear space to open this window.';
lang[`message.${ns}.window.join`]='Close the adjoining windows before joining these sections.';
for (const locale of ['en_US','en_GB']) expected.set(`${assets}/lang/${locale}.lang`,Object.entries(lang).map(([k,v])=>`${k}=${v}`).join('\n')+'\n');
expected.set('src/main/resources/mcmod.info',JSON.stringify([{modid:ns,name:'Iron Age Architecture',description:'Cob walls, timber frames, leaded windows and traditional roofs for the Iron Age series.',version:'${version}',mcversion:'${mcversion}',url:'https://github.com/MinecraftModDevelopmentMods/IronAgeArchitecture',authorList:['SkyBlade1978','FoxNekitsune'],credits:'Original 2019 scaffold and model drafts retained in repository history.',dependencies:[]}],null,2)+'\n');
expected.set('src/main/resources/pack.mcmeta',JSON.stringify({pack:{pack_format:2,description:'Iron Age Architecture resources'}},null,2)+'\n');
let failures=[];
// Remove only the exact generated frame meshes superseded by the shared wall model.
const obsolete=[...Array.from({length:4},(_,n)=>`template_frame_${n}`),
  ...woods.flatMap(wood=>Array.from({length:4},(_,n)=>`timber_frame_${wood}_${n}`))];
for(const name of obsolete) {
  const file=path.join(root,assets,'models/block',name+'.json');
  if(fs.existsSync(file)) {
    if(check) failures.push('obsolete generated frame mesh '+name);
    else fs.unlinkSync(file);
  }
}
for(const name of [...woods.map(wood=>`beam_${wood}`),'clay_tile','clay_tile_cap','smart_cob_raw','smart_cob_limewashed','smart_thatch','smart_thatch_edge']) {
  const file=path.join(root,assets,'textures/blocks',`${name}.png`);
  if(!fs.existsSync(file)) failures.push('missing material texture '+name);
  else {const png=fs.readFileSync(file);if(png.readUInt32BE(16)!==32||png.readUInt32BE(20)!==32) failures.push('material texture must be 32x32: '+name);}
}
for (const [file,content] of expected) {
  const dest=path.join(root,file);
  if (check) { if (!fs.existsSync(dest)||(Buffer.isBuffer(content)?!fs.readFileSync(dest).equals(content):fs.readFileSync(dest,'utf8')!==content)) failures.push(file); }
  else {fs.mkdirSync(path.dirname(dest),{recursive:true});fs.writeFileSync(dest,content);}
}
// Validate all local parents and texture references, including inherited slots.
for(const [file,content] of expected) if(file.includes('/models/')&&file.endsWith('.json')) {
  const value=JSON.parse(content);
  if(value.parent?.startsWith(ns+':')&&!expected.has(`${assets}/models/${value.parent.split(':')[1]}.json`)) failures.push('missing parent '+file);
  for(const texture of Object.values(value.textures||{})) if(texture.startsWith(ns+':')&&!fs.existsSync(path.join(root,`${assets}/textures/${texture.split(':')[1]}.png`))) failures.push('missing texture '+texture);
}
if(failures.length) {console.error(failures.join('\n'));process.exitCode=1;}
else console.log(`${check?'Verified':'Generated'} ${expected.size} resources; ${Object.keys(lang).filter(k=>/^(tile|item)\./.test(k)&&k.endsWith('.name')).length} visible item variants.`);
