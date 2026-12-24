package com.keendult.pour.test.ailink

/** PC 브라우저에 뜨는 연결 화면 */
internal val PAGE = """<!DOCTYPE html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Pour AI 연결</title><style>
:root{color-scheme:light dark;--bg:light-dark(#f3f4f6,#0c0f13);--card:light-dark(#fff,#151a21);--line:light-dark(#d5d9df,#2c343f);--t:light-dark(#0a0c0f,#eef1f5);--s:light-dark(#2b323c,#c6ced9);--w:light-dark(#eceef1,#1e252e)}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--t);font:16px/1.6 system-ui,"Malgun Gothic","Apple SD Gothic Neo",sans-serif;word-break:keep-all;display:grid;place-items:center;min-height:100vh;padding:24px}
main{width:100%;max-width:560px;background:var(--card);border:1px solid var(--line);border-radius:16px;padding:28px}h1{font-size:22px;margin:0 0 8px;line-height:1.35}p{margin:0 0 14px;color:var(--s)}
.n{font-size:44px;font-weight:600;letter-spacing:.12em;font-variant-numeric:tabular-nums;color:var(--t);margin:6px 0 14px}pre{background:var(--w);border-radius:10px;padding:14px;margin:0 0 12px;font:13px/1.55 ui-monospace,Consolas,monospace;white-space:pre-wrap;word-break:break-all;user-select:all}
button{font:inherit;font-weight:600;min-height:48px;padding:0 20px;border-radius:12px;border:0;background:#ff8a1f;color:#1c0f02;cursor:pointer}button:focus-visible,summary:focus-visible{outline:3px solid light-dark(#0a0c0f,#fff);outline-offset:2px}details{margin-top:18px;border-top:1px solid var(--line);padding-top:14px}summary{cursor:pointer;font-weight:600;margin-bottom:10px}[hidden]{display:none}
</style></head><body><main aria-live="polite"><h1 id="h">폰에 물어보는 중이에요</h1><p id="p"></p><div class="n" id="n" hidden></div><button id="again" hidden>다시 연결하기</button>
<section id="ok" hidden><pre id="cmd"></pre><button id="copy">복사하기</button><p id="cs" style="margin:12px 0 0">이 창을 닫으면 다시 볼 수 없어요. 다른 사람에게 보여 주지 마세요.</p>
<details><summary>"already exists"라고 나와요</summary><p>전에 연결한 적이 있어서예요. 아래를 먼저 넣고, 위 명령을 다시 넣어 주세요.</p><pre>claude mcp remove pour -s user</pre></details>
<details><summary>다른 AI 프로그램에서 쓸래요</summary><p>MCP 서버를 주소로 넣을 수 있는 프로그램이면 돼요. 설정 파일에 넣는 모양은 이래요.</p><pre id="js"></pre></details></section></main><script>
var ${'$'}=function(i){return document.getElementById(i)},id="",WHY={closed:["폰에서 AI 연결 화면을 열어 주세요","Pour의 설정 → AI 연결 화면을 켜 둔 채로 다시 연결해 주세요."],busy:["다른 기기가 연결하는 중이에요","폰에서 먼저 온 요청에 답한 뒤 다시 해 주세요."],full:["연결이 다섯 개라 더 받을 수 없어요","폰에서 안 쓰는 연결을 끊고 다시 해 주세요."],no:["폰에서 거절했어요",""],late:["시간이 지나 닫혔어요","폰의 AI 연결 화면을 연 채로 다시 연결해 주세요."],off:["폰과 연결이 끊겼어요","폰에서 Pour가 켜져 있는지, 같은 와이파이인지 확인해 주세요."]};
function say(h,p,n){${'$'}("h").textContent=h;${'$'}("p").textContent=p;${'$'}("p").hidden=!p;${'$'}("n").hidden=!n;${'$'}("n").textContent=n||"";${'$'}("again").hidden=true}
function stop(k){id="";say(WHY[k][0],WHY[k][1]);${'$'}("again").hidden=false}
function post(u,b){return fetch(u,{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify(b||{})}).then(function(r){return r.json()})}
function start(){say("폰에 물어보는 중이에요","");post("/pair").then(function(o){if(o.why)return stop(o.why);id=o.id;say("폰에서 '연결'을 눌러 주세요","폰에 뜬 번호가 아래와 같은지 먼저 확인해 주세요.",o.code.slice(0,3)+" "+o.code.slice(3));setTimeout(wait,1200)}).catch(function(){stop("off")})}
var miss=0;function wait(){var my=id;if(!my)return;post("/pair/wait",{id:my}).then(function(o){miss=0;if(o.state=="wait")setTimeout(wait,1200);else if(o.state=="ok")done(o.token);else stop(o.state)}).catch(function(){if(++miss>4)stop("off");else setTimeout(wait,1500)})}
function done(t){var u=location.origin+"/mcp";say("연결됐어요","터미널에 아래 명령을 한 번 넣어 주세요. 클로드 코드를 이미 켜 두었다면 껐다 켜면 돼요.");${'$'}("cmd").textContent='claude mcp add --transport http -s user pour '+u+' --header "Authorization: Bearer '+t+'"';${'$'}("js").textContent=JSON.stringify({mcpServers:{pour:{type:"http",url:u,headers:{Authorization:"Bearer "+t}}}},null,2);${'$'}("ok").hidden=false}
${'$'}("again").onclick=start;${'$'}("copy").onclick=function(){var r=document.createRange();r.selectNodeContents(${'$'}("cmd"));var s=getSelection();s.removeAllRanges();s.addRange(r);var ok=false;try{ok=document.execCommand("copy")}catch(e){}${'$'}("copy").textContent=ok?"복사했어요":"선택된 글을 직접 복사해 주세요"};start()
</script></body></html>"""
