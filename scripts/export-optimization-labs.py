"""Export the eight optimization reports separately from the original 13.
Requires Python 3, python-docx, Pillow; uses the existing report exporter.
This script generates diagrams, wireframes, and the media contact sheet.
It never invents screenshots or tests. Missing screenshots stay marked.
"""
from pathlib import Path
import argparse, importlib.util, json, math, os
from PIL import Image, ImageDraw, ImageFont, ImageOps

ROOT = Path(__file__).resolve().parents[1]
REPORTS = ROOT / "docs" / "optimization-labs"
EVIDENCE = REPORTS / "evidence" / "screenshots"
MEDIA = REPORTS / "evidence" / "media"
DIAGRAMS = REPORTS / "evidence" / "diagrams"
RES = ROOT / "app" / "src" / "main" / "res" / "drawable-nodpi"
INK = "#18323d"
LINE = "#526c78"
LIGHT = "#f3f7f8"
ACCENT = "#dcefeb"

def font(size, bold=False):
    candidates = [
        Path(os.environ.get("WINDIR", "C:/Windows")) / "Fonts" / ("arialbd.ttf" if bold else "arial.ttf"),
        Path("/usr/share/fonts/truetype/dejavu") / ("DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"),
        Path("/Library/Fonts") / ("Arial Bold.ttf" if bold else "Arial.ttf"),
    ]
    for path in candidates:
        if path.exists():
            return ImageFont.truetype(str(path), size)
    try:
        return ImageFont.truetype("DejaVuSans.ttf", size)
    except OSError as exc:
        raise RuntimeError("Install Arial or DejaVu Sans for Cyrillic figures") from exc

def center(draw, xy, text, size, bold=False, fill=INK):
    draw.text(xy, text, font=font(size, bold), fill=fill, anchor="mm")

def point(n, side):
    x,y,w,h = (n[k] for k in ("x","y","w","h"))
    return {"left":(x,y+h/2), "right":(x+w,y+h/2),
            "top":(x+w/2,y), "bottom":(x+w/2,y+h)}[side]

def arrow(draw, points, both=False):
    draw.line(points, fill=LINE, width=3, joint="curve")
    def head(a,b):
        dx,dy=b[0]-a[0],b[1]-a[1]
        norm=math.hypot(dx,dy)
        if norm < 1:
            return
        ux,uy=dx/norm,dy/norm
        base=(b[0]-10*ux,b[1]-10*uy)
        draw.polygon([b,(base[0]+5*uy,base[1]-5*ux),
                      (base[0]-5*uy,base[1]+5*ux)],fill=LINE)
    for a,b in reversed(list(zip(points,points[1:]))):
        if a != b:
            head(a,b)
            break
    if both:
        for a,b in zip(points,points[1:]):
            if a != b:
                head(b,a)
                break

def render_diagram(data, path):
    image=Image.new("RGB",(data["w"],data["h"]),"white")
    d=ImageDraw.Draw(image)
    center(d,(data["w"]/2,35),data["title"],24,True)
    nodes={n["id"]:n for n in data["nodes"]}
    for e in data["edges"]:
        pts=[point(nodes[e["a"]],e.get("from","bottom"))]
        pts += [tuple(p) for p in e.get("via",[])]
        pts += [point(nodes[e["b"]],e.get("to","top"))]
        arrow(d,pts,e.get("both",False))
    for n in nodes.values():
        x,y,w,h=(n[k] for k in ("x","y","w","h"))
        fill={"main":ACCENT,"warn":"#fbe7e3"}.get(n.get("tone"),LIGHT)
        d.rounded_rectangle((x,y,x+w,y+h),radius=14,fill=fill,outline="#809da4",width=2)
        for i,t in enumerate(n["t"]):
            center(d,(x+w/2,y+h/2+(i-(len(n["t"])-1)/2)*23),t,20 if i==0 else 17,i==0)
    image.save(path)

def wireframes(path):
    image=Image.new("RGB",(1440,1000),"white")
    d=ImageDraw.Draw(image)
    center(d,(720,35),"Основные экраны · схематичные макеты (не скриншоты)",26,True)
    frames=[
        ("Подключение",["Поиск комнаты","Список доступных станций","Код доступа","Подключиться","Попробовать без подключения"]),
        ("Каталог",["Поиск по названию","Избранное · счётчик","Карточка сценария 1","Карточка сценария 2","Карточка сценария 3"]),
        ("Карточка",["Название и описание","Доступные события","Открыть пульт","Учебная иллюстрация","Отметка / фото замечания"]),
        ("Пульт",["Статус сценария","Запуск / пауза / продолжение","Перезапуск / завершение","Учебные события","Последнее подтверждение"]),
        ("Журнал",["Команды и подтверждения","Время и статус","Локальные заметки","Очистить журнал"]),
        ("Настройки",["Состояние подключения","Фоновая синхронизация","Нагрузочный тест","Сведения о приложении"])
    ]
    for i,(name,items) in enumerate(frames):
        x=60+(i%3)*460;y=85+(i//3)*450;w=400;h=405
        d.rounded_rectangle((x,y,x+w,y+h),radius=22,fill=LIGHT,outline="#829ea4",width=2)
        center(d,(x+w/2,y+22),"Medical Atlas Control",16,True)
        d.line((x+15,y+41,x+w-15,y+41),fill="#bacdd0",width=2)
        center(d,(x+w/2,y+66),name,22,True)
        for j,t in enumerate(items):
            a=y+94+j*52
            fill=ACCENT if (name=="Карточка" and j==2) or (name=="Пульт" and j==1) else "white"
            d.rounded_rectangle((x+18,a,x+w-18,a+42),radius=9,fill=fill,outline="#c4d4d7",width=1)
            center(d,(x+w/2,a+21),t,15)
        d.line((x+15,y+h-43,x+w-15,y+h-43),fill="#bacdd0",width=2)
        center(d,(x+w/2,y+h-22),"Каталог  ·  Пульт  ·  Журнал  ·  Настройки",14)
    image.save(path)

def media_sheet(path):
    items=json.loads((MEDIA/"sources.json").read_text(encoding="utf-8"))
    labels={"heart":"Внутреннее строение сердца","coronary":"Коронарные сосуды","aorta":"Аорта и её ветви"}
    canvas=Image.new("RGB",(1500,790),"white")
    d=ImageDraw.Draw(canvas)
    center(d,(750,35),"Учебные иллюстрации · OpenStax College (CC BY 3.0)",26,True)
    for i,item in enumerate(items):
        key=item["key"]
        file=RES/("atlas_"+key+".webp")
        if not file.exists():
            file=MEDIA/"originals"/item["filename"]
        x=15+i*500
        with Image.open(file) as im:
            img=ImageOps.contain(im.convert("RGB"),(470,600),Image.Resampling.LANCZOS)
            canvas.paste(img,(x+(470-img.width)//2,80+(600-img.height)//2))
            dims=im.size
        center(d,(x+235,705),labels[key],20,True)
        center(d,(x+235,737),f"{dims[0]} × {dims[1]} px · {file.suffix[1:].upper()} · {file.stat().st_size/1024:.1f} КиБ",17)
    canvas.save(path)

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--group",default="__________")
    parser.add_argument("--direction",default="________________________________________")
    parser.add_argument("--out",type=Path,default=ROOT/"report-output"/"optimization")
    args=parser.parse_args()
    args.out.mkdir(parents=True,exist_ok=True)
    generated=args.out/"generated-figures"
    generated.mkdir(exist_ok=True)
    charts={}
    data=json.loads((DIAGRAMS/"diagrams.json").read_text(encoding="utf-8"))
    for name,value in data.items():
        path=generated/(name+".png")
        render_diagram(value,path)
        charts[path.name]=path
    path=generated/"opt-02-mockups.png"
    wireframes(path);charts[path.name]=path
    path=generated/"opt-05-media.png"
    media_sheet(path);charts[path.name]=path
    screens=[EVIDENCE/f"opt-04-{name}.png" for name in ("catalog","remote","journal")]
    if all(screen.exists() for screen in screens):
        sheet=Image.new("RGB",(1660,1220),LIGHT)
        for i,screen in enumerate(screens):
            with Image.open(screen) as im:
                sheet.paste(ImageOps.contain(im,(540,1200),Image.Resampling.LANCZOS),(10+i*550,10))
        path=generated/"opt-04-modules.png"
        sheet.save(path)
        charts[path.name]=path
    spec=importlib.util.spec_from_file_location("atlas_report_export",ROOT/"scripts"/"export-reports.py")
    module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
    module.REPORTS=REPORTS
    module.EVIDENCE=EVIDENCE
    module.REPORT_BRANCH="coursework/optimization-labs"
    module.SECTION_BREAKS={("lab-03","3.2"), ("lab-03","3.4"), ("lab-04","3.2"), ("lab-08","3.4")}
    module.FIGURE_PAIRS={"opt-06-coronary.png", "opt-08-v103.png", "opt-06-jpeg.png",
                         "opt-08-baseline.png", "opt-04-confirm.png", "opt-07-android.png",
                         "opt-08-periodic.png"}
    results=[]
    for path in sorted(REPORTS.glob("lab-*.md")):
        target,missing=module.export(path,args.out,args,charts)
        message=target.name+": missing figures = "+(", ".join(missing) or "none")
        results.append(message)
        print(message)
    (args.out/"EXPORT_STATUS.txt").write_text("\n".join(results)+"\n",encoding="utf-8")
    print("Optimization reports exported:",len(results))
    if len(results)!=8 or any(not row.endswith("= none") for row in results):
        raise SystemExit("Check the eight sources and EXPORT_STATUS.txt")

if __name__=="__main__":
    main()
