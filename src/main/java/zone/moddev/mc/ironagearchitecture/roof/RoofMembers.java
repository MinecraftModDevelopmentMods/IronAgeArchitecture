package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

/** Beam names are compiled only for an explicit interaction; saved geometry remains unchanged. */
public final class RoofMembers {
    private RoofMembers(){}
    public static final class Piece {
        final long at;final int kind,wood;final int[] data;
        public Piece(BlockPos at,int kind,int wood,int[] data){this.at=at.toLong();this.kind=kind;this.wood=wood;this.data=data.clone();}
        @Override public int hashCode(){return Objects.hash(at,kind,wood,Arrays.hashCode(data));}
        @Override public boolean equals(Object other){if(!(other instanceof Piece))return false;Piece p=(Piece)other;return at==p.at&&kind==p.kind&&wood==p.wood&&Arrays.equals(data,p.data);}
    }
    private static final Map<NBTTagCompound,Map<Piece,String>> CACHE=new LinkedHashMap<NBTTagCompound,Map<Piece,String>>(16,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<NBTTagCompound,Map<Piece,String>> e){return size()>12;}};
    public static void record(RoofPlan plan,BlockPos at,int kind,int wood,int[] data,String beam){if(beam!=null&&!beam.isEmpty())plan.members.put(new Piece(at,kind,wood,data),beam);}
    public static Map<Piece,String> catalogue(RoofPlan plan){NBTTagCompound key=plan.settingsCopy().write(new NBTTagCompound());synchronized(CACHE){Map<Piece,String> found=CACHE.get(key);if(found!=null)return found;RoofPlan compiled=RoofPlanner.solve(plan.settingsCopy());Map<Piece,String> result=Collections.unmodifiableMap(new HashMap<>(compiled.members));CACHE.put(key,result);return result;}}
    public static String member(Map<Piece,String> map,BlockPos at,int kind,int wood,int[] data){return map.getOrDefault(new Piece(at,kind,wood,data),"");}
}
