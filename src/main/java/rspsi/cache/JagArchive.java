package rspsi.cache;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;

import client.BZip2;
import client.Buffer;

/**
 * A .jag archive (the cache's title, config, interface and media archives), read and written
 * whole, so entries can be changed, added and removed. Entries are known by the hash of their
 * name ({@link #hash}); the names themselves are not stored.
 *
 * <p>An archive is compressed either as a whole or entry by entry; a written archive is
 * compressed the way it was read. Compression is bzip2 without its "BZh1" header, as the client
 * expects.
 */
public final class JagArchive {

    /** One entry: its name's hash and its (uncompressed) contents. */
    public record Entry(int hash, byte[] data) {
    }

    private final List<Entry> entries = new ArrayList<>();
    /** Whether the archive is compressed as a whole (else each entry is). */
    private final boolean wholeCompressed;

    private JagArchive(boolean wholeCompressed) {
        this.wholeCompressed = wholeCompressed;
    }

    /** Reads an archive as the cache stores it. */
    public static JagArchive read(byte[] src) throws IOException {
        Buffer header = new Buffer(src);
        int unpackedSize = header.read24();
        int packedSize = header.read24();
        boolean whole = packedSize != unpackedSize;
        byte[] body;
        int bodyOffset;
        if (whole) {
            body = new byte[unpackedSize];
            BZip2.decompress(src, 6, packedSize, body);
            bodyOffset = 0;
        } else {
            body = src;
            bodyOffset = 6;
        }
        Buffer in = new Buffer(body);
        in.position = bodyOffset;
        int count = in.readU16();
        int[] hashes = new int[count];
        int[] sizes = new int[count];
        int[] packedSizes = new int[count];
        for (int i = 0; i < count; i++) {
            hashes[i] = in.read32();
            sizes[i] = in.read24();
            packedSizes[i] = in.read24();
        }
        JagArchive archive = new JagArchive(whole);
        int offset = in.position;
        for (int i = 0; i < count; i++) {
            byte[] data = new byte[sizes[i]];
            if (whole) {
                System.arraycopy(body, offset, data, 0, sizes[i]);
            } else {
                BZip2.decompress(body, offset, packedSizes[i], data);
            }
            offset += packedSizes[i];
            archive.entries.add(new Entry(hashes[i], data));
        }
        return archive;
    }

    /** The hash an entry's name is stored as (case does not matter). */
    public static int hash(String name) {
        int hash = 0;
        String upper = name.toUpperCase(Locale.ROOT);
        for (int i = 0; i < upper.length(); i++) {
            hash = ((hash * 61) + upper.charAt(i)) - 32;
        }
        return hash;
    }

    /** The entries, in the order they are stored. */
    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    /** An entry's contents, or null if there is none with that name. */
    public byte[] get(String name) {
        return get(hash(name));
    }

    public byte[] get(int hash) {
        for (Entry entry : entries) {
            if (entry.hash() == hash) {
                return entry.data();
            }
        }
        return null;
    }

    /** Sets an entry's contents, adding it at the end if there is none with that name. */
    public void put(String name, byte[] data) {
        put(hash(name), data);
    }

    public void put(int hash, byte[] data) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).hash() == hash) {
                entries.set(i, new Entry(hash, data));
                return;
            }
        }
        entries.add(new Entry(hash, data));
    }

    /** Removes an entry. Returns whether there was one. */
    public boolean remove(int hash) {
        return entries.removeIf(entry -> entry.hash() == hash);
    }

    /** The archive as the cache stores it, compressed as it was when read. */
    public byte[] write() throws IOException {
        List<byte[]> stored = new ArrayList<>();
        for (Entry entry : entries) {
            stored.add(wholeCompressed ? entry.data() : compress(entry.data()));
        }
        int size = 2 + (entries.size() * 10) + stored.stream().mapToInt(data -> data.length).sum();
        Buffer body = new Buffer(new byte[size]);
        body.write16(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            body.write32(entries.get(i).hash());
            body.write24(entries.get(i).data().length);
            body.write24(stored.get(i).length);
        }
        for (byte[] data : stored) {
            body.write(data, 0, data.length);
        }

        byte[] contents = wholeCompressed ? compress(body.data) : body.data;
        Buffer out = new Buffer(new byte[6 + contents.length]);
        out.write24(body.data.length);
        out.write24(contents.length);
        out.write(contents, 0, contents.length);
        return out.data;
    }

    /** Bzip2 as the client reads it: block size 1, without the "BZh1" header. */
    static byte[] compress(byte[] data) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (BZip2CompressorOutputStream bzip = new BZip2CompressorOutputStream(bytes, 1)) {
            bzip.write(data);
        }
        byte[] compressed = bytes.toByteArray();
        return Arrays.copyOfRange(compressed, 4, compressed.length);
    }

}
