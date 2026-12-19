package dev.jdtech.jellyfin.player.local.pgs;

import java.io.ByteArrayOutputStream;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Per-track decoder of Matroska PGS samples (not timestamped SUP files). */
final class PgsDecoder {
    private static final int MAX_BYTES = 16 * 1024 * 1024;
    private static final int MAX_PIXELS = 4096 * 2160;

    static final class Layer {
        final int x, y, width, height, planeWidth, planeHeight;
        final int[] argb;

        Layer(int x, int y, int w, int h, int pw, int ph) {
            this.x = x;
            this.y = y;
            width = w;
            height = h;
            planeWidth = pw;
            planeHeight = ph;
            argb = new int[w * h];
        }
    }

    private static final class Placement {
        int id, window, x, y, sx, sy, w, h;
        boolean cropped;
    }

    private static final class ObjectData {
        final int version, w, h;
        final byte[] rle;
        int filled;
        boolean complete;

        ObjectData(int version, int w, int h, int length) {
            this.version = version;
            this.w = w;
            this.h = h;
            rle = new byte[length];
        }
    }

    private final Map<Integer, ObjectData> objects = new HashMap<>();
    private final Map<Integer, int[]> palettes = new HashMap<>();
    private final Map<Integer, int[]> windows = new HashMap<>();
    private final List<Placement> placements = new ArrayList<>(2);
    private int pw, ph, paletteId, allocated;
    private boolean hasComposition;

    void reset() {
        objects.clear();
        palettes.clear();
        windows.clear();
        placements.clear();
        allocated = pw = ph = paletteId = 0;
        hasComposition = false;
    }

    private static int u8(ByteBuffer b) { return b.get() & 0xff; }
    private static int u16(ByteBuffer b) { return b.getShort() & 0xffff; }
    private static void require(boolean ok) {
        if (!ok) throw new IllegalArgumentException("Malformed or oversized PGS data");
    }

    // null = no finished display set yet; an empty list means clear the screen.
    List<Layer> parse(byte[] data, int offset, int length) {
        try {
            require(length >= 0 && length <= MAX_BYTES && offset >= 0 && offset <= data.length - length);
            ByteBuffer in = length >= 2 && (data[offset] & 0xff) == 0x78
                    ? inflate(data, offset, length) : ByteBuffer.wrap(data, offset, length);
            List<Layer> result = null;
            while (in.hasRemaining()) {
                int tag = u8(in), size = u16(in);
                require(size <= in.remaining());
                ByteBuffer b = in.slice();
                b.limit(size);
                in.position(in.position() + size);
                switch (tag) {
                    case 0x16: composition(b); break;
                    case 0x17: window(b); break;
                    case 0x14: palette(b); break;
                    case 0x15: object(b); break;
                    case 0x80:
                        if (hasComposition) {
                            result = render();
                            placements.clear();
                            hasComposition = false;
                        }
                        break;
                    default: break;
                }
            }
            return result;
        } catch (BufferUnderflowException | IllegalArgumentException | DataFormatException badSample) {
            reset();
            return Collections.emptyList();
        }
    }

    private static ByteBuffer inflate(byte[] data, int offset, int length) throws DataFormatException {
        Inflater z = new Inflater();
        try {
            z.setInput(data, offset, length);
            byte[] chunk = new byte[8192];
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            while (!z.finished()) {
                int n = z.inflate(chunk);
                require((n > 0 || z.finished()) && n <= MAX_BYTES - out.size());
                out.write(chunk, 0, n);
            }
            return ByteBuffer.wrap(out.toByteArray());
        } finally {
            z.end();
        }
    }

    private void composition(ByteBuffer b) {
        int width = u16(b), height = u16(b);
        require(width > 0 && height > 0 && width <= 4096 && height <= 2160);
        u8(b);  // frame rate
        u16(b); // composition number
        int state = u8(b);
        if ((state & 0x80) != 0 || width != pw || height != ph) reset();
        pw = width;
        ph = height;
        u8(b); // palette update flag; palette entries are always applied by ID
        paletteId = u8(b);
        placements.clear();
        int count = u8(b);
        require(count <= 2);
        for (int i = 0; i < count; i++) {
            Placement p = new Placement();
            p.id = u16(b);
            p.window = u8(b);
            p.cropped = (u8(b) & 0x80) != 0;
            p.x = u16(b);
            p.y = u16(b);
            if (p.cropped) {
                p.sx = u16(b);
                p.sy = u16(b);
                p.w = u16(b);
                p.h = u16(b);
            }
            placements.add(p);
        }
        hasComposition = true;
    }

    private void window(ByteBuffer b) {
        windows.clear();
        int count = u8(b);
        require(count <= 2);
        for (int i = 0; i < count; i++) {
            int id = u8(b);
            windows.put(id, new int[] {u16(b), u16(b), u16(b), u16(b)});
        }
    }

    private static int clip(double x) {
        return Math.min(255, Math.max(0, (int) Math.round(x)));
    }

    private void palette(ByteBuffer b) {
        int id = u8(b);
        u8(b);
        require(b.remaining() % 5 == 0);
        int[] pal = palettes.get(id);
        if (pal == null) {
            pal = new int[256];
            palettes.put(id, pal);
        }
        boolean hd = ph > 576;
        while (b.hasRemaining()) {
            int index = u8(b);
            double y = (u8(b) - 16) * (255.0 / 219);
            double cr = u8(b) - 128, cb = u8(b) - 128;
            int a = u8(b);
            int r = clip(y + (hd ? 1.792741 : 1.596027) * cr);
            int g = clip(y - (hd ? 0.532909 : 0.812968) * cr - (hd ? 0.213249 : 0.391762) * cb);
            int blue = clip(y + (hd ? 2.112402 : 2.017232) * cb);
            pal[index] = (a << 24) | (r << 16) | (g << 8) | blue;
        }
    }

    private void object(ByteBuffer b) {
        int id = u16(b), version = u8(b), flags = u8(b);
        ObjectData obj = objects.get(id);
        if ((flags & 0x80) != 0) {
            int length = ((u8(b) << 16) | u16(b)) - 4;
            int w = u16(b), h = u16(b);
            require(w > 0 && h > 0 && w <= pw && h <= ph && length > 0);
            if (obj != null) allocated -= obj.rle.length;
            require(length <= MAX_BYTES - allocated && (obj != null || objects.size() < 64));
            obj = new ObjectData(version, w, h, length);
            allocated += length;
            objects.put(id, obj);
        }
        require(obj != null && obj.version == version && !obj.complete);
        int n = b.remaining();
        require(n <= obj.rle.length - obj.filled);
        b.get(obj.rle, obj.filled, n);
        obj.filled += n;
        if ((flags & 0x40) != 0) {
            require(obj.filled == obj.rle.length);
            obj.complete = true;
        }
    }

    private List<Layer> render() {
        List<Layer> result = new ArrayList<>(placements.size());
        int[] pal = palettes.get(paletteId);
        if (pal == null) return result;
        int budget = MAX_PIXELS;
        for (Placement p : placements) {
            ObjectData o = objects.get(p.id);
            if (o == null || !o.complete) continue;
            int x = p.x, y = p.y;
            int right = Math.min(pw, x + (p.cropped ? p.w : o.w));
            int bottom = Math.min(ph, y + (p.cropped ? p.h : o.h));
            int[] win = windows.get(p.window);
            if (win != null) {
                x = Math.max(x, win[0]);
                y = Math.max(y, win[1]);
                right = Math.min(right, win[0] + win[2]);
                bottom = Math.min(bottom, win[1] + win[3]);
            }
            if (right <= x || bottom <= y) continue;
            int sx = p.sx + x - p.x, sy = p.sy + y - p.y;
            int w = Math.min(right - x, o.w - sx), h = Math.min(bottom - y, o.h - sy);
            if (w <= 0 || h <= 0) continue;
            require(w * h <= budget);
            budget -= w * h;
            Layer layer = new Layer(x, y, w, h, pw, ph);
            decode(o, pal, layer, sx, sy);
            result.add(layer);
        }
        return result;
    }

    private static void decode(ObjectData o, int[] pal, Layer out, int sx, int sy) {
        ByteBuffer b = ByteBuffer.wrap(o.rle);
        int row = 0, x = 0;
        while (row < o.h && b.hasRemaining()) {
            int color = u8(b), run = 1;
            if (color == 0) {
                int code = u8(b);
                if (code == 0) {
                    row++;
                    x = 0;
                    continue;
                }
                run = code & 63;
                if ((code & 64) != 0) run = (run << 8) | u8(b);
                if ((code & 128) != 0) color = u8(b);
            }
            require(run > 0 && run <= o.w - x);
            if (row >= sy && row < sy + out.height) {
                int left = Math.max(x, sx), right = Math.min(x + run, sx + out.width);
                if (left < right) {
                    int base = (row - sy) * out.width - sx;
                    Arrays.fill(out.argb, base + left, base + right, pal[color]);
                }
            }
            x += run;
        }
        require(row == o.h || (row == o.h - 1 && x == o.w));
    }
}
