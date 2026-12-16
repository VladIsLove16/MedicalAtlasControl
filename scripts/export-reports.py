"""Export Markdown coursework reports to DOCX. Requires python-docx, Pillow; matplotlib for charts."""
from pathlib import Path
import argparse, csv, re
from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.shared import Cm, Pt, RGBColor
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.enum.style import WD_STYLE_TYPE
from docx.opc.constants import RELATIONSHIP_TYPE as RT

ROOT = Path(__file__).resolve().parents[1]
REPORTS = ROOT / "docs" / "reports"
EVIDENCE = REPORTS / "evidence" / "screenshots"
REPORT_BRANCH = "develop"
SECTION_BREAKS = set()
FIGURE_PAIRS = {"mos-02-catalog.png", "mos-06-picker.png", "interfaces-03-connect.png",
                "interfaces-03-control.png", "mos-04-rooms.png"}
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

def prose(doc, line, style=None):
    p = doc.add_paragraph(style=style)
    if style or line.startswith("[") or "https://" in line:
        p.alignment = WD_ALIGN_PARAGRAPH.LEFT
        p.paragraph_format.first_line_indent = Cm(0)
    pos = 0
    for m in re.finditer(r"\[([^\]]+)\]\(([^)]+)\)|(https?://\S+)", line):
        desc, url, bare = m.groups()
        if bare:
            url = bare.rstrip(".,;")
            desc = bare.split("/")[2]
        if not url.startswith("https://"):
            target = (REPORTS/url).resolve()
            kind = "tree" if target.is_dir() else "blob"
            url = f"https://github.com/VladIsLove16/MedicalAtlasControl/{kind}/{REPORT_BRANCH}/" + target.relative_to(ROOT).as_posix()
        p.add_run(clean(line[pos:m.start()]))
        link = OxmlElement("w:hyperlink")
        link.set(qn("r:id"), p.part.relate_to(url, RT.HYPERLINK, is_external=True))
        run = p.add_run(desc)
        run.font.color.rgb = RGBColor(0,89,100)
        run.underline = True
        link.append(run._r)
        p._p.append(link)
        pos = m.end() - (len(bare)-len(url) if bare else 0)
    p.add_run(clean(line[pos:]))
    if line.startswith(("Таблица ", "Листинг ", "Команды для повторения")):
        p.paragraph_format.keep_with_next = True

def pair(doc, figures):
    table = doc.add_table(rows=2, cols=2)
    height = 12 if figures[0][0]=="mos-06-picker.png" else 14
    table.rows[0].height = Cm(height+0.3)
    for row in table.rows:
        row._tr.get_or_add_trPr().append(OxmlElement("w:cantSplit"))
    for i, (filename, caption) in enumerate(figures):
        p = table.cell(0,i).paragraphs[0]
        p.paragraph_format.first_line_indent = Cm(0)
        p.paragraph_format.line_spacing = 1
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.keep_with_next = True
        p.add_run().add_picture(str(EVIDENCE/filename), height=Cm(height))
        p = table.cell(1,i).paragraphs[0]
        p.style = "Caption"
        p.add_run(caption)
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.first_line_indent = Cm(0)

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
        print("matplotlib not installed: using supplied charts if available")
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
    normal.paragraph_format.widow_control=True
    normal.paragraph_format.line_spacing=1.5; normal.paragraph_format.first_line_indent=Cm(1.25)
    normal.paragraph_format.space_after=Pt(3); normal.paragraph_format.alignment=WD_ALIGN_PARAGRAPH.JUSTIFY
    for i in range(1,10):
        st=doc.styles[f"Heading {i}"]; font(st,size=14); st.font.bold=True
        st.paragraph_format.first_line_indent=Cm(0); st.paragraph_format.space_before=Pt(10)
        st.paragraph_format.space_after=Pt(5); st.paragraph_format.keep_with_next=True
    for name in ("List Bullet","List Number","Caption"):
        st=doc.styles[name]; font(st,size=12 if name=="Caption" else 14)
        st.paragraph_format.line_spacing=1.1
    doc.styles["Caption"].paragraph_format.keep_with_next=False
    doc.styles["Caption"].paragraph_format.keep_together=True
    st=doc.styles.add_style("Listing",WD_STYLE_TYPE.PARAGRAPH); font(st,"Consolas",9)
    st.paragraph_format.line_spacing=1; st.paragraph_format.first_line_indent=Cm(0)
    st.paragraph_format.space_after=Pt(0)
    st.paragraph_format.alignment=WD_ALIGN_PARAGRAPH.LEFT
    ft=sec.footer.paragraphs[0]; ft.alignment=WD_ALIGN_PARAGRAPH.CENTER
    ft.paragraph_format.first_line_indent=Cm(0)
    field=OxmlElement("w:fldSimple"); field.set(qn("w:instr"),"PAGE"); ft._p.append(field)
    title(doc,(lines[0][2:],meta("Дисциплина"),meta("Тема")),args)
    i=next(i for i,s in enumerate(lines) if s.startswith("## "))
    missing=[]; incode=False
    while i<len(lines):
        s=lines[i]; i+=1
        if s == FENCE+"mermaid":
            i = lines.index(FENCE, i)+1  # the diagram is embedded as a figure
            continue
        if s.startswith(FENCE):
            incode=not incode; continue
        if incode:
            doc.add_paragraph(s,style="Listing"); continue
        if not s.strip(): continue
        m=re.fullmatch(r"\[FIG:([^|]+)\|(.+)\]",s)
        if m:
            name,caption=m.groups(); image=EVIDENCE/name
            if name in FIGURE_PAIRS:
                j=next((k for k in range(i,len(lines)) if lines[k].strip()),len(lines))
                other=re.fullmatch(r"\[FIG:([^|]+)\|(.+)\]",lines[j]) if j<len(lines) else None
                if other and image.exists() and (EVIDENCE/other[1]).exists():
                    pair(doc,[m.groups(),other.groups()])
                    i=j+1
                    continue
            image=charts.get(name,image)
            if image.exists():
                from PIL import Image
                with Image.open(image) as im: w,h=im.size
                width=min(15.7,14*w/h) if name!="interfaces-04-icon.png" else 4.5
                p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER
                p.paragraph_format.line_spacing=1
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
            if path.stem=="lab-03" and len(rows[0])>=4:
                widths = [2.8, 2.8, 3.3, 3.8, 3.8] if len(rows[0])==5 else [3.1, 4.3, 4.4, 4.7]
                table.autofit=False
                for col,width in zip(table.columns,widths):
                    col.width=Cm(width)
            for j,row in enumerate(rows):
                cells=table.add_row().cells
                for cell,value in zip(cells,row):
                    pp=cell.paragraphs[0]; pp.paragraph_format.first_line_indent=Cm(0)
                    pp.alignment=WD_ALIGN_PARAGRAPH.LEFT
                    if j==0:
                        shade=OxmlElement("w:shd"); shade.set(qn("w:fill"),"E2EFF1")
                        cell._tc.get_or_add_tcPr().append(shade)
                    pp.paragraph_format.line_spacing=1.0; pp.paragraph_format.space_after=Pt(3)
                    run=pp.add_run(value); run.font.size=Pt(10 if path.stem=="lab-03" else 11); run.bold=(j==0)
                    pp.paragraph_format.keep_with_next=(j==0)
                trPr=table.rows[-1]._tr.get_or_add_trPr()
                trPr.append(OxmlElement("w:cantSplit"))
                if j==0: trPr.append(OxmlElement("w:tblHeader"))
            continue
        if s.startswith("#"):
            n=len(s)-len(s.lstrip("#"))
            p=doc.add_heading(clean(s.lstrip("# ")),level=min(n-1,4))
            if (path.stem, s.partition(" ")[2].partition(" ")[0]) in SECTION_BREAKS or s.startswith("## Приложение А.") or (
                s=="## Вывод" and path.stem in ("mos-08", "mos-03", "mos-06")
            ):
                p.paragraph_format.page_break_before=True
            continue
        if s.startswith("- "):
            prose(doc,s[2:],"List Bullet"); continue
        prose(doc,s)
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
