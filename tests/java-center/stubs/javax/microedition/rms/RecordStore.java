package javax.microedition.rms;
public class RecordStore {
    public static native RecordStore openRecordStore(String name,boolean create) throws Exception;
    public native int getNumRecords();
    public native int addRecord(byte[] data,int start,int count);
    public native void setRecord(int id,byte[] data,int start,int count);
    public native byte[] getRecord(int id);
    public native void closeRecordStore();
}
