package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.util.math.BlockPos;

/** Immutable references to reusable local prisms, not a saved mesh. Coordinates are thirty-seconds of a block. */
public final class RoofCell {
    public final UUID plan;
    public final BlockPos owner;
    public final int[] timber,skin;
    public final boolean designed;
    final boolean coveredInCell;
    public final List<RoofPart> parts;
    public final List<RoofWindow> windows;
    public RoofCell(UUID plan,BlockPos owner,int[] timber,int[] skin){this.plan=plan;this.owner=owner;this.timber=timber.clone();this.skin=skin.clone();designed=false;coveredInCell=false;parts=Collections.emptyList();windows=Collections.emptyList();}
    public RoofCell(UUID plan,BlockPos owner,List<RoofPart> parts,List<RoofWindow> windows){
        this.plan=plan;
        this.owner=owner;
        this.parts=orderedParts(parts);
        if(windows.isEmpty()) this.windows=Collections.emptyList();
        else {
            List<RoofWindow> sorted=new ArrayList<>(windows);
            sorted.sort(Comparator.comparing(w->w.id));
            this.windows=Collections.unmodifiableList(sorted);
        }
        designed=true;
        timber=geometry(this.parts,false);
        skin=geometry(this.parts,true);
        coveredInCell=hasCoverInCell(this.parts);
    }
    // A clipped surface can span two cells. Only its centre's cell blocks light.
    private static boolean hasCoverInCell(List<RoofPart> parts) {
        for (int p=0;p<parts.size();p++) {
            RoofPart part=parts.get(p);
            if (part.kind!=RoofPart.COVER || part.material<=0) continue;
            int[] data=part.data;
            for (int i=0;i<data.length;i+=8) {
                double height=(data[i+7]&4)!=0 ? (data[i+3]+data[i+4]+data[i+5])/3.0 : (data[i+4]+data[i+5])*.5;
                if (height>=0 && height<32) return true;
            }
        }
        return false;
    }
    private static List<RoofPart> orderedParts(List<RoofPart> parts) {
        if(parts.isEmpty()) return Collections.emptyList();
        List<RoofPart> sorted=new ArrayList<>(parts);
        sorted.sort(Comparator.comparing(p->p.id));
        return Collections.unmodifiableList(sorted);
    }
    private static boolean contributes(int kind, boolean covering) {
        return covering?kind==RoofPart.COVER:kind==RoofPart.TIMBER||kind==RoofPart.FASCIA||kind==RoofPart.SOFFIT;
    }
    private static int[] geometry(List<RoofPart> parts, boolean covering) {
        int length=0;
        for(int i=0;i<parts.size();i++) {
            RoofPart p=parts.get(i);
            if(contributes(p.kind,covering)) length+=p.data.length;
        }
        int[] data=new int[length];
        int index=0;
        for(int i=0;i<parts.size();i++) {
            RoofPart p=parts.get(i);
            if(contributes(p.kind,covering)) {
                System.arraycopy(p.data,0,data,index,p.data.length);
                index+=p.data.length;
            }
        }
        return data;
    }
    public int estimatedBytes(){
        int n=160;
        if(!designed)return n+4*(timber.length+skin.length);
        for(int i=0;i<parts.size();i++) {
            RoofPart p=parts.get(i);
            n+=128+p.id.length()*3+p.data.length*4;
        }
        for(int i=0;i<windows.size();i++) n+=224+windows.get(i).id.length()*3;
        return n;
    }
    public boolean empty(){return designed&&parts.isEmpty()&&windows.isEmpty();}
    public boolean timber(){return timber.length>0;}
    public boolean coverable(){return skin.length>0;}
    public NBTTagCompound write(){NBTTagCompound n=new NBTTagCompound();n.setUniqueId("plan",plan);n.setLong("owner",owner.toLong());if(designed){n.setInteger("version",2);net.minecraft.nbt.NBTTagList ps=new net.minecraft.nbt.NBTTagList(),ws=new net.minecraft.nbt.NBTTagList();for(RoofPart p:parts)ps.appendTag(p.write());for(RoofWindow w:windows)ws.appendTag(w.write());n.setTag("parts",ps);n.setTag("windows",ws);}else{n.setIntArray("timber",timber);n.setIntArray("skin",skin);}return n;}
    public static RoofCell read(NBTTagCompound n){if(n.getInteger("version")==2){net.minecraft.nbt.NBTTagList ps=n.getTagList("parts",10),ws=n.getTagList("windows",10);if(ps.tagCount()>48||ws.tagCount()>8)throw new IllegalArgumentException("Too many parts in roof cell");List<RoofPart> parts=new ArrayList<>();List<RoofWindow> windows=new ArrayList<>();for(int i=0;i<ps.tagCount();i++)parts.add(RoofPart.read(ps.getCompoundTagAt(i)));for(int i=0;i<ws.tagCount();i++)windows.add(RoofWindow.read(ws.getCompoundTagAt(i)));return new RoofCell(n.getUniqueId("plan"),BlockPos.fromLong(n.getLong("owner")),parts,windows);}int[] a=n.getIntArray("timber"),b=n.getIntArray("skin");if(a.length>512||b.length>256||a.length%8!=0||b.length%8!=0)throw new IllegalArgumentException("Invalid roof cell");return new RoofCell(n.getUniqueId("plan"),BlockPos.fromLong(n.getLong("owner")),a,b);}
    @Override public boolean equals(Object o){if(!(o instanceof RoofCell))return false;RoofCell c=(RoofCell)o;return plan.equals(c.plan)&&owner.equals(c.owner)&&designed==c.designed&&parts.equals(c.parts)&&windows.equals(c.windows)&&Arrays.equals(timber,c.timber)&&Arrays.equals(skin,c.skin);}
    @Override public int hashCode(){return Objects.hash(plan,owner,designed,parts,windows,Arrays.hashCode(timber),Arrays.hashCode(skin));}
}
