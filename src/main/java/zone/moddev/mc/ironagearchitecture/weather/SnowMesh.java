package zone.moddev.mc.ironagearchitecture.weather;

import java.util.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;

/** Closed vertical snow prisms, clipped into their actual cells. */
public final class SnowMesh {
    private static final double EPS=1e-8;
    public static final SnowMesh EMPTY=new SnowMesh(Collections.emptyList(),Collections.emptyList());
    private static final Map<List<Object>,SnowMesh> CACHE=Collections.synchronizedMap(new LinkedHashMap<List<Object>,SnowMesh>(128,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<List<Object>,SnowMesh> e){return size()>128;}});
    public final boolean frosting;
    public final List<double[][]> faces;
    public final List<AxisAlignedBB> boxes;
    private SnowMesh(List<double[][]> faces,List<AxisAlignedBB> boxes){this(faces,boxes,false);}
    private SnowMesh(List<double[][]> faces,List<AxisAlignedBB> boxes,boolean frosting){this.frosting=frosting;this.faces=Collections.unmodifiableList(faces);this.boxes=Collections.unmodifiableList(boxes);}
    public static double depth(int level){return level==0?0:level==1?1.0/32:(level-1)/8.0;}
    public static SnowMesh get(SnowSurface surface,int level,int cellOffset,int icicles){return get(surface,level,cellOffset,icicles,0);}
    public static SnowMesh get(SnowSurface surface,int level,int cellOffset,int icicles,int edgeDrop){
        if(level<1||surface.empty())return EMPTY;
        List<Object> key=Arrays.asList(surface,level,cellOffset,icicles,icicles==0?0:edgeDrop);SnowMesh mesh=CACHE.get(key);if(mesh!=null)return mesh;
        double depth=depth(level);List<double[][]> out=new ArrayList<>();List<AxisAlignedBB> boxes=new ArrayList<>();
        for(double[][] top:surface.faces()){
            List<List<double[]>> polys=new ArrayList<>();List<double[]> a=new ArrayList<>(),b=new ArrayList<>();for(double[] p:top){a.add(p.clone());b.add(new double[]{p[0],p[1]+depth,p[2]});}Collections.reverse(a);polys.add(a);polys.add(b);for(int i=0;i<top.length;i++){double[] p=top[i],q=top[(i+1)%top.length];polys.add(new ArrayList<>(Arrays.asList(p.clone(),q.clone(),new double[]{q[0],q[1]+depth,q[2]},new double[]{p[0],p[1]+depth,p[2]})));}
            polys=clip(polys,cellOffset,true);polys=clip(polys,cellOffset+1,false);
            for(List<double[]> poly:polys){double[][] f=clean(poly,cellOffset);if(f!=null)out.add(f);}
            if(level>1)collision(top,depth,cellOffset,boxes);
        }
        // Small, closed decorative icicles. Only exposed sides approved by the server are supplied.
        if(icicles!=0&&level>=2)for(EnumFacing side:EnumFacing.HORIZONTALS)if((icicles&(1<<side.getHorizontalIndex()))!=0){double[] anchor=icicleAnchor(surface,side);if(anchor==null)continue;double x=anchor[0],y=anchor[1]-edgeDrop/32.0,z=anchor[2];double len=Math.max(0,Math.min(Math.min(.5,.16+depth*.35),y+.99));double[][] p={{x-.025,y,z-.025},{x+.025,y,z-.025},{x+.025,y,z+.025},{x-.025,y,z+.025},{x,y-len,z}};for(int i=0;i<4;i++){List<List<double[]>> v=clip(clip(Collections.singletonList(new ArrayList<>(Arrays.asList(p[i],p[(i+1)%4],p[4]))),cellOffset,true),cellOffset+1,false);for(List<double[]> f:v){double[][] q=clean(f,cellOffset);if(q!=null)out.add(q);}}}
        mesh=out.isEmpty()?EMPTY:new SnowMesh(out,boxes,level==1);CACHE.put(key,mesh);return mesh;
    }
    public static boolean occupies(SnowSurface s,int level,int dy,int edges){return occupies(s,level,dy,edges,0);}
    public static boolean occupies(SnowSurface s,int level,int dy,int edges,int edgeDrop){double low=s.minY,high=s.maxY;if(dy<0){if(level<2)return false;double len=Math.min(.5,.16+depth(level)*.35);for(EnumFacing side:EnumFacing.HORIZONTALS)if((edges&(1<<side.getHorizontalIndex()))!=0){double[] anchor=icicleAnchor(s,side);if(anchor!=null&&anchor[1]-edgeDrop/32.0-len<0)return true;}return false;}return high+depth(level)>dy+1e-8&&low<dy+1-1e-8;}
    public double volume(){double v=0;for(double[][] f:faces)for(int i=1;i+1<f.length;i++){double[] a=f[0],b=f[i],c=f[i+1];v+=(a[0]*(b[1]*c[2]-b[2]*c[1])+a[1]*(b[2]*c[0]-b[0]*c[2])+a[2]*(b[0]*c[1]-b[1]*c[0]))/6;}return Math.max(0,v);}
    private static double[] icicleAnchor(SnowSurface surface,EnumFacing side){
        double[][] anchors=surface.icicleAnchors;
        if(anchors==null){
            anchors=anchors(surface);
            surface.icicleAnchors=anchors;
        }
        return anchors[side.getHorizontalIndex()];
    }
    private static double[][] anchors(SnowSurface surface){
        Map<Long,double[][]> boundary=new HashMap<>();for(double[][] face:surface.faces())for(int i=0;i<face.length;i++){double[] a=face[i],b=face[(i+1)%face.length];long pa=pointKey(a),pb=pointKey(b),key=(Math.min(pa,pb)<<16)|Math.max(pa,pb);if(boundary.containsKey(key))boundary.remove(key);else boundary.put(key,new double[][]{a,b,normal(face)});}
        double[][] result=new double[4][];
        for(EnumFacing side:EnumFacing.HORIZONTALS){
        double best=-1e9,length=0;double[] anchor=null;for(double[][] edge:boundary.values()){double[] a=edge[0],b=edge[1];double dx=b[0]-a[0],dz=b[2]-a[2],run=Math.hypot(dx,dz);if(run<EPS||edge[2]==null||edge[2][0]*side.getFrontOffsetX()+edge[2][2]*side.getFrontOffsetZ()<.05||(-dz*side.getFrontOffsetX()+dx*side.getFrontOffsetZ())/run<.5)continue;double x=(a[0]+b[0])*.5,z=(a[2]+b[2])*.5,score=x*side.getFrontOffsetX()+z*side.getFrontOffsetZ();if(score>best+EPS||Math.abs(score-best)<EPS&&run>length){best=score;length=run;anchor=new double[]{Math.max(.025,Math.min(.975,x+side.getFrontOffsetX()/64.0)),(a[1]+b[1])*.5,Math.max(.025,Math.min(.975,z+side.getFrontOffsetZ()/64.0))};}}
            result[side.getHorizontalIndex()]=anchor;
        }
        return result;
    }
    public static double edgeHeight(SnowSurface s,EnumFacing f){double[] a=icicleAnchor(s,f);return a==null?Double.NaN:a[1];}
    private static long pointKey(double[] p){return Math.round(p[0]*32)*1089+Math.round(p[1]*32)*33+Math.round(p[2]*32);}
    public static int cached(){return CACHE.size();}
    public static double height(SnowSurface surface,double x,double z){double h=Double.NaN;for(double[][] f:surface.faces())for(int i=1;i+1<f.length;i++){double y=height(f[0],f[i],f[i+1],x,z);if(!Double.isNaN(y))h=Double.isNaN(h)?y:Math.max(h,y);}return h;}
    private static double height(double[] a,double[] b,double[] c,double x,double z){double d=(b[2]-c[2])*(a[0]-c[0])+(c[0]-b[0])*(a[2]-c[2]);if(Math.abs(d)<EPS)return Double.NaN;double u=((b[2]-c[2])*(x-c[0])+(c[0]-b[0])*(z-c[2]))/d,v=((c[2]-a[2])*(x-c[0])+(a[0]-c[0])*(z-c[2]))/d;if(u<-EPS||v<-EPS||u+v>1+EPS)return Double.NaN;return u*a[1]+v*b[1]+(1-u-v)*c[1];}
    private static void collision(double[][] top,double depth,int offset,List<AxisAlignedBB> boxes){
        // Clip each triangle into fine strips; height error is bounded by strip width times pitch.
        for(int t=1;t+1<top.length;t++){double[] a=top[0],b=top[t],c=top[t+1],n=normal(new double[][]{a,b,c});if(n==null||Math.abs(n[1])<EPS)continue;int xs=Math.max(1,Math.min(256,(int)Math.ceil(32*Math.abs(n[0]/n[1])))),zs=Math.max(1,Math.min(256,(int)Math.ceil(32*Math.abs(n[2]/n[1]))));if(xs>=zs)xs=Math.max(xs,16);else zs=Math.max(zs,16);
            for(int z=0;z<zs;z++)for(int x=0;x<xs;x++){List<double[]> poly=new ArrayList<>(Arrays.asList(a,b,c));poly=plane(plane(plane(plane(poly,0,x/(double)xs,true),0,(x+1)/(double)xs,false),2,z/(double)zs,true),2,(z+1)/(double)zs,false);if(poly.size()<3)continue;double lo=1e9,hi=-1e9,x0=1,x1=0,z0=1,z1=0;for(double[] p:poly){lo=Math.min(lo,p[1]);hi=Math.max(hi,p[1]+depth);x0=Math.min(x0,p[0]);x1=Math.max(x1,p[0]);z0=Math.min(z0,p[2]);z1=Math.max(z1,p[2]);}lo=Math.max(0,lo-offset);hi=Math.min(1,hi-offset);if(hi>lo+EPS&&x1>x0+EPS&&z1>z0+EPS)boxes.add(new AxisAlignedBB(x0,lo,z0,x1,hi,z1));}
        }
    }
    private static List<List<double[]>> clip(List<List<double[]>> faces,double y,boolean above){List<List<double[]>> out=new ArrayList<>();List<double[]> cap=new ArrayList<>();boolean outside=false,inside=false;for(List<double[]> f:faces)for(double[] p:f){if(above?p[1]<y-EPS:p[1]>y+EPS)outside=true;else inside=true;}for(List<double[]> f:faces){List<double[]> p=plane(f,1,y,above);if(p.size()>=3)out.add(p);for(double[] v:p)if(Math.abs(v[1]-y)<EPS){boolean found=false;for(double[] q:cap)if(distance(v,q)<EPS*EPS)found=true;if(!found)cap.add(v);}}if(outside&&inside&&cap.size()>=3){double x=0,z=0;for(double[] p:cap){x+=p[0];z+=p[2];}final double cx=x/cap.size(),cz=z/cap.size();cap.sort(Comparator.comparingDouble(p->Math.atan2(p[2]-cz,p[0]-cx)));if(!above)Collections.reverse(cap);out.add(cap);}return out;}
    private static List<double[]> plane(List<double[]> p,int axis,double edge,boolean above){List<double[]> out=new ArrayList<>();if(p.isEmpty())return out;double[] a=p.get(p.size()-1);boolean ai=above?a[axis]>=edge-EPS:a[axis]<=edge+EPS;for(double[] b:p){boolean bi=above?b[axis]>=edge-EPS:b[axis]<=edge+EPS;if(ai!=bi){double t=(edge-a[axis])/(b[axis]-a[axis]);out.add(new double[]{a[0]+(b[0]-a[0])*t,a[1]+(b[1]-a[1])*t,a[2]+(b[2]-a[2])*t});}if(bi)out.add(b.clone());a=b;ai=bi;}return out;}
    private static double[][] clean(List<double[]> p,int offset){List<double[]> out=new ArrayList<>();for(double[] q:p){double[] v={q[0],q[1]-offset,q[2]};if(out.isEmpty()||distance(v,out.get(out.size()-1))>EPS*EPS)out.add(v);}if(out.size()>1&&distance(out.get(0),out.get(out.size()-1))<EPS*EPS)out.remove(out.size()-1);if(out.size()<3)return null;double[][] v=out.toArray(new double[0][]);return normal(v)==null?null:v;}
    public static double[] normal(double[][] p){double[] a=p[0];for(int i=1;i+1<p.length;i++){double[] b=p[i],c=p[i+1];double[] n={(b[1]-a[1])*(c[2]-a[2])-(b[2]-a[2])*(c[1]-a[1]),(b[2]-a[2])*(c[0]-a[0])-(b[0]-a[0])*(c[2]-a[2]),(b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])};double len=Math.sqrt(n[0]*n[0]+n[1]*n[1]+n[2]*n[2]);if(len>EPS){for(int j=0;j<3;j++)n[j]/=len;return n;}}return null;}
    public RayTraceResult trace(BlockPos pos,Vec3d start,Vec3d end){double best=Double.POSITIVE_INFINITY;double[] bestNormal=null,o={start.xCoord-pos.getX(),start.yCoord-pos.getY(),start.zCoord-pos.getZ()},d={end.xCoord-start.xCoord,end.yCoord-start.yCoord,end.zCoord-start.zCoord};for(double[][] f:faces){double[] n=normal(f);if(n==null)continue;for(int i=1;i+1<f.length;i++){double t=triangle(o,d,f[0],f[i],f[i+1]);if(t>=0&&t<=1&&t<best){best=t;bestNormal=n;}}}if(bestNormal==null)return null;RayTraceResult hit=new RayTraceResult(start.addVector(d[0]*best,d[1]*best,d[2]*best),EnumFacing.getFacingFromVector((float)bestNormal[0],(float)bestNormal[1],(float)bestNormal[2]),pos);hit.subHit=9001;return hit;}
    private static double triangle(double[] o,double[] d,double[] a,double[] b,double[] c){double[] e={b[0]-a[0],b[1]-a[1],b[2]-a[2]},f={c[0]-a[0],c[1]-a[1],c[2]-a[2]},p={d[1]*f[2]-d[2]*f[1],d[2]*f[0]-d[0]*f[2],d[0]*f[1]-d[1]*f[0]};double det=e[0]*p[0]+e[1]*p[1]+e[2]*p[2];if(Math.abs(det)<EPS)return -1;double[] s={o[0]-a[0],o[1]-a[1],o[2]-a[2]};double u=(s[0]*p[0]+s[1]*p[1]+s[2]*p[2])/det;if(u<-EPS||u>1+EPS)return -1;double[] q={s[1]*e[2]-s[2]*e[1],s[2]*e[0]-s[0]*e[2],s[0]*e[1]-s[1]*e[0]};double v=(d[0]*q[0]+d[1]*q[1]+d[2]*q[2])/det;if(v<-EPS||u+v>1+EPS)return -1;return(f[0]*q[0]+f[1]*q[1]+f[2]*q[2])/det;}
    private static double distance(double[] a,double[] b){double x=a[0]-b[0],y=a[1]-b[1],z=a[2]-b[2];return x*x+y*y+z*z;}
}
