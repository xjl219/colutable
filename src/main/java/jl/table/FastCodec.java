package jl.table;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

public final class FastCodec {
    public  static byte[] compress(byte[] src) {
            if (src == null || src.length == 0) return new byte[0];
            try {
                ByteArrayOutputStream bos = new ByteArrayOutputStream(src.length / 2 + 16);
                try (DeflaterOutputStream dos = new DeflaterOutputStream(bos,
                        new Deflater(Deflater.BEST_SPEED, true))) {
                    dos.write(src);
                }
                return bos.toByteArray();
            } catch (IOException e) { throw new RuntimeException(e); }
        }

    public   static byte[] decompress(byte[] compressed) {
            if (compressed == null || compressed.length == 0) return new byte[0];
            try {
                ByteArrayInputStream bis = new ByteArrayInputStream(compressed);
                try (InflaterInputStream iis = new InflaterInputStream(bis)) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = iis.read(buf)) != -1) bos.write(buf, 0, n);
                    return bos.toByteArray();
                }
            } catch (IOException e) { throw new RuntimeException(e); }
        }

       public static byte[] compressString(String s) {
            if (s == null) return new byte[0];
            return compress(s.getBytes(StandardCharsets.UTF_8));
        }

    public static String decompressString(byte[] compressed) {
            if (compressed == null || compressed.length == 0) return "";
            return new String(decompress(compressed), StandardCharsets.UTF_8);
        }
    }