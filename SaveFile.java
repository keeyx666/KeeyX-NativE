package com.x.keeyx.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Baca/tulis berkas .imlsave: gzip berisi JSON (sama dengan Core.gunzip / Core.gzip di versi JavaScript). */
public final class SaveFile {
  private SaveFile() {}

  public static byte[] gunzip(byte[] buf) throws java.io.IOException {
    if (buf.length > 1 && (buf[0] & 0xff) == 0x1f && (buf[1] & 0xff) == 0x8b) {
      try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(buf), 1 << 16)) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(buf.length * 6);
        byte[] t = new byte[1 << 16]; int n;
        while ((n = in.read(t)) > 0) out.write(t, 0, n);
        return out.toByteArray();
      }
    }
    return buf; // bukan gzip: sudah teks biasa
  }

  public static byte[] gzip(byte[] data) throws java.io.IOException {
    ByteArrayOutputStream bo = new ByteArrayOutputStream(data.length / 4 + 64);
    try (GZIPOutputStream gz = new GZIPOutputStream(bo, 1 << 16) {{ def.setLevel(java.util.zip.Deflater.BEST_COMPRESSION); }}) { gz.write(data); }
    return bo.toByteArray();
  }

  /** Muat save dari byte berkas. */
  public static Json.Obj load(byte[] file) throws java.io.IOException {
    String text = new String(gunzip(file), StandardCharsets.UTF_8);
    if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1);
    Object o = Json.parse(text);
    if (!(o instanceof Json.Obj)) throw new java.io.IOException("Bukan berkas save 73ml");
    return (Json.Obj) o;
  }

  /** Simpan save ke byte berkas (gzip). */
  public static byte[] save(Json.Obj save) throws java.io.IOException {
    return gzip(Json.stringify(save).getBytes(StandardCharsets.UTF_8));
  }
}
