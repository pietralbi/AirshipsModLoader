package aml;

import java.io.*;

// Check framing and identity only. Never resolve a class or interpret bytecode.
final class ClassFile {
    static void check(byte[] bytes,String name) throws IOException {
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readInt()!=0xcafebabe) throw new IOException("invalid magic");
        in.readUnsignedShort();
        int major=in.readUnsignedShort();
        if (major<45 || major>Integer.parseInt(System.getProperty("java.class.version").split("[.]")[0]))
            throw new IOException("unsupported class version "+major);
        int count=in.readUnsignedShort();
        int[] classes=new int[count];
        String[] strings=new String[count];
        for (int i=1;i<count;i++) {
            switch (in.readUnsignedByte()) {
                case 1: strings[i]=in.readUTF(); break;
                case 7: classes[i]=in.readUnsignedShort(); break;
                case 8: case 16: case 19: case 20: skip(in,2); break;
                case 15: skip(in,3); break;
                case 3: case 4: case 9: case 10: case 11: case 12:
                case 17: case 18: skip(in,4); break;
                case 5: case 6:
                    if (++i>=count) throw new IOException("invalid wide constant");
                    skip(in,8);
                    break;
                default: throw new IOException("invalid constant pool tag");
            }
        }
        in.readUnsignedShort();
        int self=in.readUnsignedShort();
        if (self>=count || classes[self]>=count || !name.equals(strings[classes[self]]))
            throw new IOException("wrong target class");
        in.readUnsignedShort();
        skip(in,2*in.readUnsignedShort());
        for (int section=0;section<2;section++) { // fields, then methods
            for (int n=in.readUnsignedShort();n>0;n--) {
                skip(in,6);
                attributes(in);
            }
        }
        attributes(in);
        if (in.available()!=0) throw new IOException("trailing class data");
    }

    private static void attributes(DataInputStream in) throws IOException {
        for (int n=in.readUnsignedShort();n>0;n--) {
            in.readUnsignedShort();
            skip(in,in.readInt());
        }
    }

    private static void skip(DataInputStream in,int length) throws IOException {
        if (length<0 || in.skipBytes(length)!=length) throw new EOFException("invalid class length");
    }
}
