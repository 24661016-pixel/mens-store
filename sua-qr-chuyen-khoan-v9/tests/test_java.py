#!/usr/bin/env python3
"""Compile V9 renderer with lightweight ZXing signatures; validate NAPAS test vectors."""
from pathlib import Path
import subprocess
import tempfile
import textwrap

ROOT = Path(__file__).resolve().parents[1]
JAVASRC = ROOT / "src/main/java/com/example/mens_store/service/VietQrLocalRenderer.java"
STUBS = {
 "org/springframework/beans/factory/annotation/Value.java": "package org.springframework.beans.factory.annotation; public @interface Value { String value(); }",
 "org/springframework/stereotype/Service.java": "package org.springframework.stereotype; public @interface Service {}",
 "org/springframework/web/util/UriComponentsBuilder.java": "package org.springframework.web.util; public class UriComponentsBuilder {}",
 "com/google/zxing/BarcodeFormat.java": "package com.google.zxing; public enum BarcodeFormat { QR_CODE }",
 "com/google/zxing/EncodeHintType.java": "package com.google.zxing; public enum EncodeHintType { ERROR_CORRECTION, MARGIN }",
 "com/google/zxing/WriterException.java": "package com.google.zxing; public class WriterException extends Exception {}",
 "com/google/zxing/common/BitMatrix.java": "package com.google.zxing.common; public class BitMatrix { public int getWidth(){return 320;} public int getHeight(){return 320;} public boolean get(int x,int y){return ((x/5+y/5)%5)==0;}}",
 "com/google/zxing/qrcode/decoder/ErrorCorrectionLevel.java": "package com.google.zxing.qrcode.decoder; public enum ErrorCorrectionLevel { M }",
 "com/google/zxing/qrcode/QRCodeWriter.java": "package com.google.zxing.qrcode; import java.util.Map; import com.google.zxing.*; import com.google.zxing.common.BitMatrix; public class QRCodeWriter { public BitMatrix encode(String payload, BarcodeFormat format, int w, int h, Map<EncodeHintType, ?> hints) throws WriterException { if(payload.isEmpty())throw new WriterException(); return new BitMatrix(); }}",
 "com/example/mens_store/service/TestPayload.java": textwrap.dedent('''
 package com.example.mens_store.service;
 import java.nio.charset.StandardCharsets;
 import java.util.Base64;
 public class TestPayload {
   public static void main(String[] args) {
     String dynamic=VietQrLocalRenderer.buildPayload("970407","19036688889999",2500000L,"HD0012");
     String known="00020101021238580010A000000727012800069704070114190366888899990208QRIBFTTA5303704540725000005802VN62100806HD00126304A938";
     if(!known.equals(dynamic)) throw new AssertionError("NAPAS dynamic fixture mismatch: "+dynamic);
     String staticFixture="00020101021138570010A00000072701270006970403011200110123456780208QRIBFTTA53037045802VN6304";
     if(!"F4E5".equals(VietQrLocalRenderer.crc16(staticFixture))) throw new AssertionError("CRC static vector");
     BankTransferService bank = new BankTransferService("970407", "Techcombank", "19036688889999", "TEST ACCOUNT");
     if(!bank.isConfigured()) throw new AssertionError("Configured bank should be valid");
     String uri=bank.createQrUrl(2500000L,"HD0012");
     if(!uri.startsWith("data:image/svg+xml;base64,")) throw new AssertionError("Invalid data uri");
     String svg=new String(Base64.getDecoder().decode(uri.substring(uri.indexOf(',')+1)), StandardCharsets.UTF_8);
     if(!svg.contains("<svg")||!svg.contains("<path")||svg.contains("19036688889999")) throw new AssertionError("Incorrect SVG");
     try { VietQrLocalRenderer.buildPayload("970407","19036688889999",-3L,"HD0012"); throw new AssertionError("negative amount accepted"); } catch (IllegalArgumentException ok) {}
     try { VietQrLocalRenderer.buildPayload("970407","19036688889999",200L,"X".repeat(26)); throw new AssertionError("long memo accepted"); } catch (IllegalArgumentException ok) {}
     System.out.println("JAVA 21 + NAPAS FIXTURES OK");
   }
 }
 '''),
}
with tempfile.TemporaryDirectory(prefix="mens-vietqr-v9-javac-") as tmp:
    base=Path(tmp); allfiles=[]
    for name, contents in STUBS.items():
        p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(contents,encoding='utf8');allfiles.append(str(p))
    allfiles.append(str(JAVASRC))
    # Compile the actual BankTransferService after the V9 installer transformed the source.
    fixture=base/'project'
    from importlib.util import spec_from_file_location, module_from_spec
    spec=spec_from_file_location('installer',ROOT/'install.py');installer=module_from_spec(spec);spec.loader.exec_module(installer)
    baseline=Path('/mnt/data/work_vietqr_fix/base')
    for name in (installer.BANK,installer.POM):
        dest=fixture/name;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes((baseline/name).read_bytes())
    patched=installer.plan(fixture)
    for name,contents in patched.items():
        dest=fixture/name;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(contents)
    allfiles.append(str(fixture/installer.BANK))
    out=base/'out';out.mkdir()
    subprocess.run(['javac','--release','21','-encoding','UTF-8','-d',str(out),*allfiles],check=True)
    subprocess.run(['java','-cp',str(out),'com.example.mens_store.service.TestPayload'],check=True)
