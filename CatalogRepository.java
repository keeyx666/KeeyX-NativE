package com.x.keeyx.core;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Memuat katalog klub/liga dari assets tanpa menulis atau mengubah berkas katalog. */
public final class CatalogRepository {
    private CatalogRepository() {}

    public static Katalog load(Context context) throws IOException {
        try (InputStream in = context.getAssets().open("catalog/katalog.json");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[16384];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return Katalog.fromJson(new String(out.toByteArray(), StandardCharsets.UTF_8));
        }
    }
}
