'use strict';
const shapes={
 heart:'<path d="M20.5 5.5a5.3 5.3 0 0 0-7.5 0l-1 1-1-1a5.3 5.3 0 0 0-7.5 7.5l8.5 8 8.5-8a5.3 5.3 0 0 0 0-7.5Z"/>',
 thumb:'<path d="M7.5 10 12 3q.7-1 1.8-.5 2 .8 1.1 4L14.2 9H20a2 2 0 0 1 1.9 2.6L19.6 19a2.8 2.8 0 0 1-2.7 2H10a5 5 0 0 1-2.5-.8ZM2 10h5.5v11H2z"/>',
 home:'<path d="M3 4.5q4-1.6 9 1.6 5-3.2 9-1.6v14Q17 17 12 20q-5-3-9-1.5zM12 6v14"/>',
 library:'<path d="M4 4v16M9 4v16M14 5l5 15M3 6h2M8 16h2M14 8l2-.7"/>',
 stats:'<path d="M4 20v-6m8 6V4m8 16V9" stroke-width="2.8"/>',
 settings:'<path d="M3 7h3m5 0h10m-18 10h10m5 0h3"/><circle cx="8.5" cy="7" r="2.5"/><circle cx="15.5" cy="17" r="2.5"/>',
 right:'<path d="M4 12h16m-7-7 7 7-7 7"/>',left:'<path d="M20 12H4m7-7-7 7 7 7"/>',
 down:'<path d="m6 9 6 6 6-6"/>',close:'<path d="m6 6 12 12M6 18 18 6"/>',
 refresh:'<path d="M20 11a8 8 0 1 0-2 7M20 4v7h-7"/>',
 ext:'<path d="M14 4h6v6m0-6L9 15m1-10H4v15h15v-6"/>',
 check:'<path d="m4 12 5 5L20 6"/>',timer:'<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
 help:'<circle cx="12" cy="12" r="9"/><path d="M9 9a3 3 0 1 1 4.2 2.8Q12 12.4 12 14m0 3h.01"/>',
 search:'<circle cx="10" cy="10" r="6.5"/><path d="m15 15 6 6"/>',
 cloud:'<path d="M6 18a4.5 4.5 0 0 1-.7-8.9A6.7 6.7 0 0 1 18 8.5a4.8 4.8 0 1 1 .3 9.5Z"/>',
 bookmark:'<path d="M6 4q0-1 1-1h10q1 0 1 1v17l-6-4-6 4z"/>'
};
function icon(k,size=23,filled=false){return '<svg aria-hidden="true" width="'+size+'" height="'+size+'" viewBox="0 0 24 24" fill="'+(filled?'currentColor':'none')+'" stroke="currentColor" stroke-width="1.85" stroke-linecap="round" stroke-linejoin="round">'+shapes[k]+'</svg>'}
const logo='<svg aria-hidden="true" width="38" height="38" viewBox="0 0 44 44"><rect width="44" height="44" rx="14" fill="#143a40"/><circle cx="29" cy="12.5" r="4.3" fill="#ffb772"/><path fill="#fffbed" d="M5 18L21 22L38 12L24 28L14 34L17 26Z"/><path fill="#60cfb1" d="M17 26L38 12L24 28L14 34Z"/></svg>';
function plate(a){
 let seed=7;for(const c of a.id)seed=(seed*31+c.charCodeAt(0))%65521;
 const rand=()=>((seed=seed*16807%2147483647)/2147483647);
 const type=a.topic==='RF'?0:1+seed%3;
 const [base,back,ink,glow]=[['#0d3440','#295c63','#80dcca','#ffb46f'],['#472f47','#9a514a','#ffd598','#f37453'],['#1b3853','#3d6593','#b2e3ed','#f5ba66'],['#163f37','#426d52','#c2e8b3','#ffc776']][type];
 let s='<svg class="art" preserveAspectRatio="xMidYMid slice" viewBox="0 0 420 184" aria-hidden="true"><rect width="420" height="184" fill="'+base+'"/>';
 const circle=(x,y,r,f)=>'<circle cx="'+x+'" cy="'+y+'" r="'+r+'" fill="'+f+'"/>';
 const line=(d,f,w=1,o=1)=>'<path d="'+d+'" stroke="'+f+'" stroke-width="'+w+'" opacity="'+o+'" fill="none"/>';
 for(let i=0;i<80;i++)s+=circle(rand()*420,rand()*184,rand()*.85+.12,i%3?ink:glow);
 if(type===0){
   const tilt=seed%20;
   s+='<g opacity=".32">';
   for(let i=-1;i<17;i++)s+=line('M'+i*28+' 0v184',back);
   for(let i=0;i<8;i++)s+=line('M0 '+i*28+'h420',back);
   s+='</g>';
   for(let i=0;i<9;i++)s+=line('M-28 '+(151+i*6)+'Q132 '+(72+i*3)+' 259 '+(159+i*3)+'T470 119',ink,.8,.36);
   s+=circle(316,56,30,glow);
   for(let i=0;i<4;i++)s+=line('M'+(277-i*10)+' 56a'+(39+i*10)+' '+(39+i*10)+' 0 0 1 '+(78+i*20)+' 0',glow,.75,.45);
   s+='<g transform="translate(152 110) rotate('+(-30+tilt/3)+')">';
   for(let i=1;i<6;i++)s+=line('M'+(20+i*20)+' -'+(6+i*10)+'q'+(12+i*4)+' '+(6+i*10)+' 0 '+(12+i*20),ink,1.4,.95-i*.105);
   s+='<path d="M0 -63 Q-90 0 0 63Q-25 0 0-63" fill="'+ink+'"/><path d="M0 -63 Q-25 0 0 63Q26 0 0-63" fill="'+back+'"/>';
   for(let i=-2;i<=2;i++)s+=line('M-2 -60Q'+(i*11)+' 0 -2 60',ink,1,.65);
   s+=line('M-6 -44L34 0L-6 44M-18 0H35','#fff4d8',1.8)+circle(34,0,4,glow)+'</g>';
   s+='<path d="M109 130L83 193H101L121 145L144 192H158L125 128Z" fill="'+ink+'"/>'+circle(117,131,8,base)+circle(117,131,4,glow);
 } else if(type===1 || type===3){
   s+=circle(245+rand()*65,67,47,glow);
   for(let j=0;j<5;j++){
     let d='M-10 200';for(let i=-1;i<45;i++){let y=89+j*17+Math.sin(i/5+j*2)*22+Math.sin(i*.27+j)*9+rand()*5;d+='L'+i*10+' '+y}
     s+='<path d="'+d+'L440 200Z" fill="'+(j%2?base:back)+'" stroke="'+ink+'" stroke-width=".8"/>';
     for(let i=1;i<6;i++)s+='<g transform="translate(0 '+(i*3)+')">'+line(d,ink,.55,.3)+'</g>';
   }
 } else {
   s+=circle(198,101,46,glow);
   for(let i=0;i<13;i++)s+='<ellipse cx="198" cy="101" rx="'+(69+10*i)+'" ry="'+(11+4*i)+'" transform="rotate('+(i*3-36)+' 198 101)" stroke="'+ink+'" stroke-width=".85" fill="none" opacity=".8"/>';
   s+=circle(298,59,13,ink)+circle(139,134,9,back);
 }
 return s+'</svg>';
}
