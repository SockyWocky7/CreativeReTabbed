package com.sockywocky.creativeretabbed.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public final class GrowingBuffer {

    // Constants
    private static final int INITIAL_BYTES = 256 * 1024;

    // State
    private final int maxBytes;

    private byte[] data = new byte[INITIAL_BYTES];
    private int size;
    private boolean complete;
    private IOException failure;

    // Construction
    public GrowingBuffer(int maxBytes) {
        this.maxBytes = maxBytes;
    }

    // Writing
    public synchronized void append(byte[] chunk, int length) {
        if (complete) {
            return;
        }
        if (size + length > maxBytes) {
            fail(new IOException("stream exceeded " + maxBytes + " bytes"));
            return;
        }
        if (size + length > data.length) {
            int grown = Math.max(size + length, Math.min(maxBytes, data.length * 2));
            data = Arrays.copyOf(data, grown);
        }
        System.arraycopy(chunk, 0, data, size, length);
        size += length;
        notifyAll();
    }

    public synchronized void finish() {
        complete = true;
        notifyAll();
    }

    public synchronized void fail(IOException cause) {
        if (failure == null) {
            failure = cause;
        }
        complete = true;
        notifyAll();
    }

    // Status
    public synchronized boolean failed() {
        return failure != null;
    }

    public synchronized boolean isComplete() {
        return complete;
    }

    public synchronized int buffered() {
        return size;
    }

    // Reading
    public InputStream view() {
        return new View();
    }

    private final class View extends InputStream {

        private int pos;

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n < 0 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(byte[] target, int off, int len) throws IOException {
            if (len == 0) {
                return 0;
            }
            synchronized (GrowingBuffer.this) {
                while (pos >= size && !complete) {
                    try {
                        GrowingBuffer.this.wait();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IOException("interrupted while waiting for stream data", e);
                    }
                }
                if (failure != null) {
                    throw failure;
                }
                if (pos >= size) {
                    return -1;
                }
                int n = Math.min(len, size - pos);
                System.arraycopy(data, pos, target, off, n);
                pos += n;
                return n;
            }
        }
    }
}
