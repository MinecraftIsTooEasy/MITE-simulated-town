package com.trhsy.sim.network;

import net.minecraft.Packet;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * 数据缓冲适配器——方法名与 RIC 的 {@code PacketByteBuf} 一致，
 * 底层走 1.6.4 原生 {@link Packet} 的静态读写工具（字符串走 {@code Packet.writeString/readString}，
 * 与原生包的网络编码完全同构）。
 */
public final class SimBuf {

    private static final int MAX_STRING = 256;

    private final DataInput in;
    private final DataOutput out;

    private SimBuf(DataInput in, DataOutput out) {
        this.in = in;
        this.out = out;
    }

    public static SimBuf read(DataInput in) {
        return new SimBuf(in, null);
    }

    public static SimBuf write(DataOutput out) {
        return new SimBuf(null, out);
    }

    public int readInt() {
        try {
            return in.readInt();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void writeInt(int v) {
        try {
            out.writeInt(v);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean readBoolean() {
        try {
            return in.readBoolean();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void writeBoolean(boolean v) {
        try {
            out.writeBoolean(v);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public long readLong() {
        try {
            return in.readLong();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void writeLong(long v) {
        try {
            out.writeLong(v);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public float readFloat() {
        try {
            return in.readFloat();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void writeFloat(float v) {
        try {
            out.writeFloat(v);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public double readDouble() {
        try {
            return in.readDouble();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void writeDouble(double v) {
        try {
            out.writeDouble(v);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public String readString() {
        try {
            return Packet.readString(in, MAX_STRING);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    public void writeString(String s) {
        try {
            Packet.writeString(s == null ? "" : s, out);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
