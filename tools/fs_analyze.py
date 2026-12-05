import io, statistics
rows=[]
for line in io.open(r"C:\yq-build\fs.txt", encoding="utf-8", errors="ignore"):
    p=line.strip().split(",")
    if len(p)<23: continue
    try: v=[int(x) for x in p[:23]]
    except: continue
    rows.append(v)
print("frames", len(rows))
tot=[];ui=[];draw=[];gpu=[]
for v in rows:
    tot.append((v[16]-v[2])/1e6)
    ui.append((v[12]-v[7])/1e6)
    draw.append((v[15]-v[14])/1e6)
    gpu.append(v[18]/1e6)
def s(name,a):
    a=sorted(a)
    n=len(a)
    q=lambda p: a[min(n-1,int(p*n))]
    print(f"{name}: p50={q(.5):.1f} p90={q(.9):.1f} p95={q(.95):.1f} max={a[-1]:.1f}")
s("总帧时长", tot); s("UI线程(记录绘制)", ui); s("GPU提交", draw); s("DequeueBuffer", gpu)
worst=sorted(zip(tot,ui,draw), reverse=True)[:8]
print("最慢帧 (总, UI, 提交):")
for w in worst: print("  %.1f  %.1f  %.1f"%w)
