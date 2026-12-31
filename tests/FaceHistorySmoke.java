package com.cpfilmz.careercreator;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Local storage adapter models the exact prior-state contract; real SAF needs device testing. */
public class FaceHistorySmoke {
    private static void check(boolean b,String m){if(!b)throw new AssertionError(m);}
    interface Job{void run()throws Exception;}
    static void reject(Job j)throws Exception{try{j.run();throw new AssertionError("Expected refusal");}catch(IOException ok){}}
    static class Memory implements FaceHistory.Access{
        Map<Integer,byte[]> files=new HashMap<>();boolean fail,partial;
        public byte[] read(int id){return files.get(id);}
        public void write(int id,byte[] expected,byte[] data)throws IOException{
            if(!Arrays.equals(expected,files.get(id)))throw new IOException("Changed");
            if(fail)throw new IOException("Simulated failure");
            if(partial){files.put(id,new byte[]{data[0]});throw new IOException("Simulated interrupted write");}
            files.put(id,data.clone());
        }
        public void remove(int id,byte[] expected)throws IOException{
            if(!Arrays.equals(expected,files.get(id)))throw new IOException("Changed");files.remove(id);
        }
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("face-history-test").toFile();FaceHistory h=new FaceHistory(dir);Memory fs=new Memory();
        byte[] a={1,2,3},b={4,5,6,7},c={9,8,7};String game="folder-A";
        h.apply(game,"Player A",100,a,false,fs);
        check(Arrays.equals(a,fs.read(100))&&h.entries(game).size()==1,"Install receipt");
        FaceHistory.Entry first=h.entries(game).get(0);
        reject(()->h.apply(game,"Player A",100,b,false,fs));
        h.apply(game,"Player A",100,b,true,fs);
        FaceHistory.Entry second=h.entries(game).get(0);
        check(Arrays.equals(h.backup(second),a)&&Arrays.equals(fs.read(100),b),"Replacement backup");
        reject(()->h.undo(game,first,fs));reject(()->h.undo("wrong",second,fs));
        fs.files.put(100,c);reject(()->h.undo(game,second,fs));
        check(Arrays.equals(fs.read(100),c),"External change protected");
        fs.files.put(100,b);h.undo(game,second,fs);check(Arrays.equals(fs.read(100),a),"Restored prior bytes");
        h.undo(game,first,fs);check(fs.read(100)==null&&h.entries(game).isEmpty(),"Removed only new file");
        fs.files.put(101,a);fs.fail=true;reject(()->h.apply(game,"Player B",101,b,true,fs));fs.fail=false;
        check(Arrays.equals(fs.read(101),a)&&h.entries(game).isEmpty(),"Failed write leaves prior bytes");
        h.apply(game,"Player B",101,b,true,fs);
        FaceHistory.Entry persisted=new FaceHistory(dir).entries(game).get(0);
        check(Arrays.equals(new FaceHistory(dir).backup(persisted),a),"Persisted original");
        check(h.entries("folder-B").isEmpty(),"Folder isolation");
        h.undo(game,persisted,fs);check(Arrays.equals(a,fs.read(101)),"Restoration after restart");
        fs.partial=true;reject(()->h.apply(game,"Player B",101,b,true,fs));fs.partial=false;
        FaceHistory.Entry interrupted=h.entries(game).get(0);
        check(Arrays.equals(a,h.backup(interrupted)),"Original retained despite interrupted write");
        reject(()->h.undo(game,interrupted,fs));check(fs.read(101).length==1,"Partial state not silently overwritten");
        fs.files.put(101,a);h.undo(game,interrupted,fs);check(h.entries(game).isEmpty(),"Receipt cleared after external verified restoration");
        for(File f:Objects.requireNonNull(dir.listFiles()))f.delete();dir.delete();
        System.out.println("PASS face history: new / replacement, stacked undo, immutable original, external-change refusal, failure recovery, folder isolation, restart");
    }
}
