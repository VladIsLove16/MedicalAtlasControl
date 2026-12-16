"""Export Markdown coursework reports to DOCX. Requires python-docx, Pillow; matplotlib for charts."""
from pathlib import Path
import argparse, csv, re
from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.shared import Cm, Pt, RGBColor
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.enum.style import WD_STYLE_TYPE

ROOT = Path(__file__).resolve().parents[1]
REPORTS = ROOT / "docs" / "reports"
EVIDENCE = REPORTS / "evidence" / "screenshots"
FENCE = chr(96) * 3

def font(style, name="Times New Roman", size=14):
    style.font.name = name
    style.font.size = Pt(size)
    style.font.color.rgb = RGBColor(0,0,0)

def title(doc, meta, args):
    def centered(s, size=14, bold=False, before=0, after=0):
        p = doc.add_paragraph()
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.space_before = Pt(before)
        p.paragraph_format.space_after = Pt(after)
        p.paragraph_format.first_line_indent = Cm(0)
        p.paragraph_format.line_spacing = 1.15
        r = p.add_run(s); r.font.size = Pt(size); r.bold = bold
    centered("ФЕДЕРАЛЬНОЕ ГОСУДАРСТВЕННОЕ АВТОНОМНОЕ ОБРАЗОВАТЕЛЬНОЕ УЧРЕЖДЕНИЕ ВЫСШЕГО ОБРАЗОВАНИЯ", 11)
    centered("МОСКОВСКИЙ ПОЛИТЕХНИЧЕСКИЙ УНИВЕРСИТЕТ", 15, True, 12, 24)
    centered("Факультет информационных технологий")
    centered("Кафедра информатики и информационных технологий", after=20)
    p = doc.add_paragraph("Направление подготовки: " + args.direction)
    p.paragraph_format.first_line_indent = Cm(0)
    centered(meta[0], 18, True, 26, 12)
    centered("Дисциплина: " + meta[1], 14, False, 0, 10)
    centered("Тема: " + meta[2], 14, True, 0, 20)
    for line in ["Выполнил: студент группы " + args.group, "Перевозчиков Владислав Юрьевич",
                 "Дата, подпись __________________", "Проверил: ______________________",
                 "Оценка: ______   Дата, подпись __________", "Замечания: _____________________"]:
        p = doc.add_paragraph(line)
        p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
        p.paragraph_format.first_line_indent = Cm(0)
        p.paragraph_format.line_spacing = 1.15
        p.paragraph_format.space_after = Pt(6)
    centered("Москва", 14, False, 26, 0)
    centered("2026")
    doc.add_page_break()

def clean(s):
    s = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r"\1 (\2)", s)
    return s.replace("**", "").replace(chr(96), "")

def make_charts(out):
    charts={}
    try:
        import matplotlib
        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        from statistics import median
        rows=list(csv.DictReader((REPORTS/"evidence/performance-layout.csv").open(encoding="utf-8")))
        vals=[median([float(r["first_layout_ms"]) for r in rows if r["mode"]==m]) for m in ("eager","lazy")]
        fig, ax=plt.subplots(figsize=(6,3.3))
        bars=ax.bar(["Column","LazyColumn"],vals)
        ax.set_ylabel("Медиана, мс"); ax.set_title("Время до первого layout (500 карточек)")
        ax.bar_label(bars,fmt="%.2f",padding=3); ax.set_ylim(0,max(vals)*1.18); fig.tight_layout()
        path=out/"coursework-layout.png"; fig.savefig(path,dpi=180); plt.close(fig); charts[path.name]=path
        rows=list(csv.DictReader((REPORTS/"evidence/performance-frames-memory.csv").open(encoding="utf-8")))
        fig, axs=plt.subplots(1,2,figsize=(7,3.3))
        for ax,key,div,ylabel in [(axs[0],"janky_percent",1,"Janky frames, %"),(axs[1],"total_pss_kib",1024,"PSS, МиБ")]:
            vals=[float(r[key])/div for r in rows]
            bars=ax.bar(["Column","LazyColumn"],vals)
            ax.bar_label(bars,fmt="%.2f",padding=2); ax.set_ylabel(ylabel); ax.set_ylim(0,max(vals)*1.22)
        fig.tight_layout(); path=out/"coursework-frames.png"; fig.savefig(path,dpi=180); plt.close(fig); charts[path.name]=path
    except ImportError:
        print("matplotlib not installed: chart placeholders retained")
    return charts

def export(path, out, args, charts):
    lines=path.read_text(encoding="utf-8").splitlines()
    def meta(key):
        prefix="**"+key+":** "
        return next(x[len(prefix):] for x in lines if x.startswith(prefix))
    doc=Document()
    sec=doc.sections[0]; sec.page_width=Cm(21); sec.page_height=Cm(29.7)
    sec.left_margin=Cm(3); sec.right_margin=Cm(1.5); sec.top_margin=Cm(2); sec.bottom_margin=Cm(2)
    sec.different_first_page_header_footer=True
    normal=doc.styles["Normal"]; font(normal)
    normal.paragraph_format.line_spacing=1.5; normal.paragraph_format.first_line_indent=Cm(1.25)
    normal.paragraph_format.space_after=Pt(3); normal.paragraph_format.alignment=WD_ALIGN_PARAGRAPH.JUSTIFY
    for i in range(1,10):
        st=doc.styles[f"Heading {i}"]; font(st,size=14); st.font.bold=True
        st.paragraph_format.first_line_indent=Cm(0); st.paragraph_format.space_before=Pt(10)
        st.paragraph_format.space_after=Pt(5); st.paragraph_format.keep_with_next=True
    for name in ("List Bullet","List Number","Caption"):
        st=doc.styles[name]; font(st,size=12 if name=="Caption" else 14)
    st=doc.styles.add_style("Listing",WD_STYLE_TYPE.PARAGRAPH); font(st,"Consolas",9)
    st.paragraph_format.line_spacing=1; st.paragraph_format.first_line_indent=Cm(0)
    st.paragraph_format.space_after=Pt(0)
    ft=sec.footer.paragraphs[0]; ft.alignment=WD_ALIGN_PARAGRAPH.CENTER
    field=OxmlElement("w:fldSimple"); field.set(qn("w:instr"),"PAGE"); ft._p.append(field)
    title(doc,(lines[0][2:],meta("Дисциплина"),meta("Тема")),args)
    i=next(i for i,s in enumerate(lines) if s.startswith("## "))
    missing=[]; incode=False
    while i<len(lines):
        s=lines[i]; i+=1
        if s.startswith(FENCE):
            incode=not incode; continue
        if incode:
            doc.add_paragraph(s,style="Listing"); continue
        if not s.strip(): continue
        m=re.fullmatch(r"\[FIG:([^|]+)\|(.+)\]",s)
        if m:
            name,caption=m.groups(); image=EVIDENCE/name
            if not image.exists(): image=charts.get(name,image)
            if image.exists():
                from PIL import Image
                with Image.open(image) as im: w,h=im.size
                width=min(15.7,15.0*w/h)
                p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER
                p.paragraph_format.first_line_indent=Cm(0)
                p.add_run().add_picture(str(image),width=Cm(width))
                p.paragraph_format.keep_with_next=True
            else:
                p=doc.add_paragraph("[Требуется фактический снимок: "+name+"]")
                p.paragraph_format.first_line_indent=Cm(0); missing.append(name)
            p=doc.add_paragraph(caption,style="Caption"); p.alignment=WD_ALIGN_PARAGRAPH.CENTER
            p.paragraph_format.first_line_indent=Cm(0); continue
        if s.startswith("|") and s.endswith("|"):
            block=[s]
            while i<len(lines) and lines[i].startswith("|") and lines[i].endswith("|"):
                block.append(lines[i]); i+=1
            rows=[[clean(c.strip()) for c in r.strip("|").split("|")] for r in block if not re.fullmatch(r"[|\-: ]+",r)]
            table=doc.add_table(rows=0,cols=len(rows[0])); table.style="Table Grid"
            for j,row in enumerate(rows):
                cells=table.add_row().cells
                for cell,value in zip(cells,row):
                    pp=cell.paragraphs[0]; pp.paragraph_format.first_line_indent=Cm(0)
                    pp.paragraph_format.line_spacing=1.0; pp.paragraph_format.space_after=Pt(3)
                    run=pp.add_run(value); run.font.size=Pt(11); run.bold=(j==0)
                trPr=table.rows[-1]._tr.get_or_add_trPr()
                trPr.append(OxmlElement("w:cantSplit"))
                if j==0: trPr.append(OxmlElement("w:tblHeader"))
            continue
        if s.startswith("#"):
            n=len(s)-len(s.lstrip("#")); doc.add_heading(clean(s.lstrip("# ")),level=min(n-1,4)); continue
        if s.startswith("- "):
            doc.add_paragraph(clean(s[2:]),style="List Bullet"); continue
        doc.add_paragraph(clean(s))
    target=out/(path.stem+".docx"); doc.save(target)
    return target,missing

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--group",default="__________")
    parser.add_argument("--direction",default="________________________________________")
    parser.add_argument("--out",type=Path,default=ROOT/"report-output")
    args=parser.parse_args(); args.out.mkdir(parents=True,exist_ok=True)
    charts=make_charts(args.out); results=[]
    for path in sorted(REPORTS.glob("*.md")):
        if path.name=="README.md": continue
        target,missing=export(path,args.out,args,charts)
        results.append(f"{target.name}: missing figures = "+(", ".join(missing) or "none"))
        print(results[-1])
    (args.out/"EXPORT_STATUS.txt").write_text("\n".join(results)+"\n",encoding="utf-8")
    print("Reports exported:",len(results))

if __name__=="__main__":
    main()
