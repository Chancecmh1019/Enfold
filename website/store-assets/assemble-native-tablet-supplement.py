#!/usr/bin/env python3
"""Package independently verified Enfold tablet capture runs for selection."""
import argparse
import csv
import hashlib
import io
import json
from pathlib import Path
from zipfile import ZipFile, ZIP_STORED
from PIL import Image

FORMS={"land":(1920,1080), "port":(1080,1920)}
NAMES=["light-detail-poster","light-inbox","light-collections","light-collection-items",
       "light-detail-pdf","dark-detail-poster","light-capture-menu","dark-settings-appearance"]
BANNED=("models","test","fail","package","failure")
def digest(blob): return hashlib.sha256(blob).hexdigest()

def main(files, output):
 reports=[]
 for form, file in zip(FORMS, files, strict=True):
  with ZipFile(file) as f:
   records=json.loads(f.read("evidence.json"))
   assert records["orientation"]==form and len(records["captures"])==records["unique_count"]
   assert records["unique_count"]>=29, f"Only {records['unique_count']} screenshots for {form}"
   assert records["locale"]=="zh-TW"
   assert records["commit"].isalnum() and len(records["commit"])==40
   reports.append((form,file,records))
 with ZipFile(output,"w",ZIP_STORED) as z:
  all_rows=[]
  for form,file,report in reports:
   z.writestr(f"{form}/capture-evidence.json",json.dumps(report,ensure_ascii=False,indent=2))
   source_dimensions=set()
   seen=set()
   with ZipFile(file) as src:
    verified={}
    for row in report["captures"]:
     name=row["file"]
     content=src.read("bar-free/"+name)
     assert digest(content)==row["output_sha256"]
     original=src.read("capture-sources/"+name)
     assert digest(original)==row["source_sha256"]
     with Image.open(io.BytesIO(content)) as image:
      image.verify()
     with Image.open(io.BytesIO(content)) as image, Image.open(io.BytesIO(original)) as raw:
      assert list(image.size)==row["output_pixels"] and list(raw.size)==row["original_pixels"]
      assert raw.convert("RGB").crop(tuple(row["crop"])).tobytes()==image.convert("RGB").tobytes()
      source_dimensions.add(image.size)
      unique=digest(image.tobytes());assert unique not in seen;seen.add(unique)
      verified[name]=(content,image.copy(),row)
    assert len(source_dimensions)==1
    chosen=[n+".png" for n in NAMES if n+".png" in verified]
    for n in sorted(set(verified)-set(chosen)):
     if len(chosen)==8: break
     if not any(s in n for s in BANNED) and not n.startswith("first-run"): chosen.append(n)
    assert len(chosen)>=4
    for index,(name,(blob,im,row)) in enumerate(verified.items(),1):
     output_name=f"{form}/actual-crops/{index:02d}-{name}";z.writestr(output_name,blob)
     target=Image.new("RGB",FORMS[form],"#111412" if "dark" in name else "#F2F4E9")
     im.thumbnail(target.size,Image.Resampling.LANCZOS)
     target.paste(im,((target.width-im.width)//2,(target.height-im.height)//2))
     result=io.BytesIO();target.save(result,"JPEG",quality=94,optimize=True,subsampling=0)
     jpeg=result.getvalue()
     assert len(jpeg)<8_000_000
     variant=f"{form}/exact-ratio/{index:02d}-{Path(name).stem}.jpg"
     z.writestr(variant,jpeg)
     if name in chosen:
      z.writestr(f"{form}/shortlist/{chosen.index(name)+1:02d}-{Path(name).stem}.jpg",jpeg)
     all_rows.append([form,report["commit"],output_name,digest(blob),variant,digest(jpeg)])
  csv_file=io.StringIO()
  csv_rows=csv.writer(csv_file)
  csv_rows.writerow(["orientation","commit","actual","actual_sha256","exact_ratio","ratio_sha256"])
  csv_rows.writerows(all_rows)
  z.writestr("provenance.csv",csv_file.getvalue())
  z.writestr("README.md","""# Enfold native Pixel C emulated tablet screenshot supplement

This supplement contains two independently captured AOSP Pixel C native orientations, using Enfold's standard release configuration with a one-off emulator certificate and fictional data. No physical device, native ChromeOS or foldable is represented. This is not a Play upload or Google approval.

'actual-crops' removes only the Android status and native task/navigation bars. 'exact-ratio' fits the same real UI without stretching, with a neutral matte and no added claims. 'shortlist' contains up to eight suggested images per orientation. Use one device category's maximum eight screenshots across orientations, not eight per orientation, and cross-check against final production binaries.

Screenshots and operations failed to capture are enumerated separately in capture-evidence.json. Existing test output is not evidence that unrelated features work.
""")
 with ZipFile(output) as z: assert z.testzip() is None
 print(output, output.stat().st_size, digest(output.read_bytes()))

if __name__=="__main__":
 p=argparse.ArgumentParser(description=__doc__)
 p.add_argument("landscape",type=Path);p.add_argument("portrait",type=Path)
 p.add_argument("output",type=Path)
 a=p.parse_args();main([a.landscape,a.portrait],a.output)
