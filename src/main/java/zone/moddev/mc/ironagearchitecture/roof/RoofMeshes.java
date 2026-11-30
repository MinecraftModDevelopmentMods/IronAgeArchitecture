package zone.moddev.mc.ironagearchitecture.roof;

import java.util.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.*;

/** Reusable clipped prism kit. No world access, house meshes or dependency on client classes. */
public final class RoofMeshes {
    private static final double EPS=1e-8;
    private static final Map<Key,Mesh> CACHE=Collections.synchronizedMap(new LinkedHashMap<Key,Mesh>(256,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<Key,Mesh> e){return size()>4096;}});
    public static final Mesh EMPTY=new Mesh(Collections.emptyList(),Collections.emptyList());
    private RoofMeshes(){}
    /** Compare in world coordinates before allocating the translated boxes returned to Minecraft. */
    public static void addCollisionBoxes(List<AxisAlignedBB> local, BlockPos pos, AxisAlignedBB query, List<AxisAlignedBB> result) {
        int x=pos.getX(), y=pos.getY(), z=pos.getZ();
        for (int i=0; i<local.size(); i++) {
            AxisAlignedBB box=local.get(i);
            if (box.maxX+x>query.minX && box.minX+x<query.maxX
                    && box.maxY+y>query.minY && box.minY+y<query.maxY
                    && box.maxZ+z>query.minZ && box.minZ+z<query.maxZ)
                result.add(box.offset(pos));
        }
    }
    public static final class Key {
        final int[] wood,skin;final int cover;final int hash;final List<RoofPart> parts;final List<RoofWindow> windows;
        public Key(RoofCell cell,int cover){wood=cell.timber;skin=cell.skin;this.cover=cell.designed?0:cover;parts=cell.parts;windows=cell.windows;int h=31*(31*Arrays.hashCode(wood)+Arrays.hashCode(skin))+this.cover;for(RoofPart p:parts)h=31*h+p.geometryHash();for(RoofWindow w:windows)h=31*h+w.geometryHash();hash=h;}
        @Override public int hashCode(){return hash;}
        @Override public boolean equals(Object o){if(!(o instanceof Key))return false;Key k=(Key)o;if(cover!=k.cover||!Arrays.equals(wood,k.wood)||!Arrays.equals(skin,k.skin)||parts.size()!=k.parts.size()||windows.size()!=k.windows.size())return false;for(int i=0;i<parts.size();i++)if(!parts.get(i).geometryEquals(k.parts.get(i)))return false;for(int i=0;i<windows.size();i++)if(!windows.get(i).geometryEquals(k.windows.get(i)))return false;return true;}
    }
    public static final class Face {
        public final double[][] vertices;public final double[] normal;public final boolean skin;
        public final int partIndex,kind,material,detail;
        Face(List<double[]> v,boolean skin){this(v,skin,-1,-1,0,0);}
        Face(List<double[]> v,boolean skin,int slot,int kind,int material,int detail){vertices=v.toArray(new double[0][]);this.skin=skin;partIndex=slot;this.kind=kind;this.material=material;this.detail=detail;double[] n=cross(vertices[0],vertices[1],vertices[2]);double d=Math.sqrt(dot(n,n));normal=new double[]{n[0]/d,n[1]/d,n[2]/d};}
        Face tagged(int slot,int kind,int material,int detail){return new Face(Arrays.asList(vertices),skin,slot,kind,material,detail);}
    }
    public static final class Mesh {
        public final List<Face> faces;public final List<AxisAlignedBB> boxes;public final AxisAlignedBB bounds;
        Mesh(List<Face> faces,List<AxisAlignedBB> boxes){this.faces=Collections.unmodifiableList(faces);this.boxes=Collections.unmodifiableList(boxes);AxisAlignedBB b=null;for(AxisAlignedBB a:boxes)b=b==null?a:b.union(a);bounds=b==null?new AxisAlignedBB(0,0,0,0,0,0):b;}
        public RayTraceResult trace(BlockPos at,Vec3d from,Vec3d to){double best=2;Face hit=null;double[] o={from.xCoord-at.getX(),from.yCoord-at.getY(),from.zCoord-at.getZ()},d={to.xCoord-from.xCoord,to.yCoord-from.yCoord,to.zCoord-from.zCoord};for(Face f:faces)for(int i=1;i<f.vertices.length-1;i++){double t=triangle(o,d,f.vertices[0],f.vertices[i],f.vertices[i+1]);if(t>=0&&t<=1&&t<best){best=t;hit=f;}}if(hit==null)return null;RayTraceResult result=new RayTraceResult(from.addVector(d[0]*best,d[1]*best,d[2]*best),EnumFacing.getFacingFromVector((float)hit.normal[0],(float)hit.normal[1],(float)hit.normal[2]),at);if(hit.partIndex>=0)result.hitInfo=hit.partIndex;return result;}
    }
    public static Mesh get(RoofCell cell,int cover){if(cell==null)return EMPTY;Key key=new Key(cell,cover);Mesh mesh=CACHE.get(key);if(mesh!=null)return mesh;List<Face> faces=new ArrayList<>();List<AxisAlignedBB> boxes=new ArrayList<>();if(cell.designed){for(int i=0;i<cell.parts.size();i++){RoofPart p=cell.parts.get(i);if(p.kind==RoofPart.WINDOW||p.kind==RoofPart.COVER&&p.material==0)continue;if(p.kind==RoofPart.GUTTER){Mesh gm=RoofGutters.mesh(p);for(Face f:gm.faces)faces.add(f.tagged(i,p.kind,p.material,0));boxes.addAll(gm.boxes);continue;}int start=faces.size();pieces(p.data,p.kind==RoofPart.COVER,p.kind==RoofPart.COVER&&p.material!=1?.25:1,faces,boxes);for(int j=start;j<faces.size();j++)faces.set(j,faces.get(j).tagged(i,p.kind,p.material,0));}for(RoofWindow w:cell.windows){Mesh wm=RoofWindowGeometry.mesh(w);int slot=-1;for(int i=0;i<cell.parts.size();i++)if(cell.parts.get(i).id.equals(w.id)){slot=i;break;}for(Face f:wm.faces)faces.add(f.tagged(slot,RoofPart.WINDOW,w.style,f.detail));boxes.addAll(wm.boxes);}}else{pieces(cell.timber,false,1,faces,boxes);if(cover>0)pieces(cell.skin,true,cover==1?1:.25,faces,boxes);}if(cell.designed)timberJoints(faces);mesh=faces.isEmpty()?EMPTY:new Mesh(faces,boxes);CACHE.put(key,mesh);return mesh;}
    public static void prepare(RoofCell cell){if(cell.designed)get(cell,0);else for(int c=0;c<4;c++)get(cell,c);}
    public static int cached(){return CACHE.size();}
    /** Timber owns a shared face. Apply at mesh compilation so saved roofs benefit too. */
    private static void timberJoints(List<Face> faces) {
        List<Face> timber=new ArrayList<>();
        boolean hasWall=false;
        for(Face f:faces){if(f.kind==RoofPart.TIMBER)timber.add(f);hasWall|=f.kind==RoofPart.WALL;}
        if(!hasWall||timber.isEmpty())return;
        List<Face> result=new ArrayList<>();
        for(Face face:faces){
            if(face.kind!=RoofPart.WALL){result.add(face);continue;}
            List<double[]> original=Arrays.asList(face.vertices);
            List<List<double[]>> visible=new ArrayList<>();visible.add(original);
            int axis=0;for(int i=1;i<3;i++)if(Math.abs(face.normal[i])>Math.abs(face.normal[axis]))axis=i;
            int x=(axis+1)%3,y=(axis+2)%3;
            for(Face beam:timber){
                if(Math.abs(dot(face.normal,beam.normal))<1-EPS)continue;
                double plane=0;for(int i=0;i<3;i++)plane+=face.normal[i]*(beam.vertices[0][i]-face.vertices[0][i]);
                if(Math.abs(plane)>EPS||!overlapBounds(face,beam,x,y))continue;
                List<List<double[]>> remaining=new ArrayList<>();
                double cx=0,cy=0;for(double[] p:beam.vertices){cx+=p[x]/beam.vertices.length;cy+=p[y]/beam.vertices.length;}
                for(List<double[]> polygon:visible){
                    List<double[]> inside=polygon;
                    for(int i=0;i<beam.vertices.length&&inside.size()>=3;i++){
                        double[] a=beam.vertices[i],b=beam.vertices[(i+1)%beam.vertices.length];
                        double sign=Math.signum((b[x]-a[x])*(cy-a[y])-(b[y]-a[y])*(cx-a[x]));
                        List<double[]> outside=clipJoint(inside,a,b,x,y,sign,false);
                        if(outside.size()>=3)remaining.add(outside);
                        inside=clipJoint(inside,a,b,x,y,sign,true);
                    }
                }
                visible=remaining;if(visible.isEmpty())break;
            }
            if(visible.size()==1&&visible.get(0)==original){result.add(face);continue;}
            for(List<double[]> polygon:visible){
                int start=result.size();add(result,polygon,face.skin);
                for(int i=start;i<result.size();i++)result.set(i,result.get(i).tagged(face.partIndex,face.kind,face.material,face.detail));
            }
        }
        faces.clear();faces.addAll(result);
    }
    private static boolean overlapBounds(Face a,Face b,int x,int y){
        for(int axis:new int[]{x,y}){
            double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY,otherLo=lo,otherHi=hi;
            for(double[] p:a.vertices){lo=Math.min(lo,p[axis]);hi=Math.max(hi,p[axis]);}
            for(double[] p:b.vertices){otherLo=Math.min(otherLo,p[axis]);otherHi=Math.max(otherHi,p[axis]);}
            if(Math.min(hi,otherHi)-Math.max(lo,otherLo)<=EPS)return false;
        }
        return true;
    }
    private static List<double[]> clipJoint(List<double[]> polygon,double[] a,double[] b,int x,int y,double sign,boolean inside){
        List<double[]> out=new ArrayList<>();if(polygon.isEmpty())return out;
        double[] prior=polygon.get(polygon.size()-1);double before=sign*((b[x]-a[x])*(prior[y]-a[y])-(b[y]-a[y])*(prior[x]-a[x]));
        for(double[] p:polygon){
            double after=sign*((b[x]-a[x])*(p[y]-a[y])-(b[y]-a[y])*(p[x]-a[x]));
            if((before>0)!=(after>0)){
                double t=before/(before-after);double[] cut=new double[3];for(int i=0;i<3;i++)cut[i]=prior[i]+t*(p[i]-prior[i]);out.add(cut);
            }
            if(inside?after>=0:after<=0)out.add(p);
            prior=p;before=after;
        }
        return out;
    }
    /** Faces of one covering, clipped exactly as in the rendered roof. Weather doesn't need collision boxes. */
    public static List<Face> coveringFaces(int[] geometry,boolean thick) {
        List<Face> faces=new ArrayList<>();
        pieces(geometry,true,thick?1:.25,faces,null);
        return faces;
    }
    public static Mesh drawing(RoofCell c){if(c==null||!c.designed)return get(c,0);List<RoofPart> parts=new ArrayList<>();for(RoofPart p:c.parts)parts.add(p.kind==RoofPart.COVER&&p.material==0?p.withMaterial(1):p);return get(new RoofCell(c.plan,c.owner,parts,c.windows),0);}
    private static void pieces(int[] data,boolean skin,double scale,List<Face> faces,List<AxisAlignedBB> boxes){for(int i=0;i<data.length;i+=8){if((data[i+7]&4)!=0){trianglePrism(data,i,skin,scale,faces,boxes);continue;}double a=data[i]/32.0,b=data[i+1]/32.0,c=data[i+2]/32.0,d=data[i+3]/32.0,h=data[i+4]/32.0,j=data[i+5]/32.0,depth=data[i+6]/32.0*scale;boolean axis=(data[i+7]&1)!=0,wall=(data[i+7]&2)!=0;double low=wall?(short)data[i+6]/32.0:Math.min(0,depth),low1=wall?(short)(data[i+6]>>16)/32.0:low,high=wall?0:Math.max(0,depth);
        double[][] p={{a,h+low,c},{b,j+low1,c},{b,j+low1,d},{a,h+low,d},{a,h+high,c},{b,j+high,c},{b,j+high,d},{a,h+high,d}};
        List<List<double[]>> polys=new ArrayList<>();for(int[] f:new int[][]{{0,1,2,3},{4,7,6,5},{0,4,5,1},{3,2,6,7},{0,3,7,4},{1,5,6,2}}){List<double[]> v=new ArrayList<>();for(int n:f){double[] q=p[n];v.add(axis?new double[]{q[2],q[1],q[0]}:q.clone());}if(axis)Collections.reverse(v);polys.add(v);}polys=clip(polys,0,true);polys=clip(polys,1,false);for(List<double[]> v:polys)add(faces,v,skin);
        // At most 32 slices across a steep slope: conservative error is <= 1/16.
        if(boxes==null)continue;
        for(int u=0;u<32;u++){double x0=Math.max(a,u/32.0),x1=Math.min(b,(u+1)/32.0);if(x1<=x0+EPS)continue;double y0=h+(j-h)*(x0-a)/(b-a),y1=h+(j-h)*(x1-a)/(b-a),bottom=Math.max(0,Math.min(y0+low+(low1-low)*(x0-a)/(b-a),y1+low+(low1-low)*(x1-a)/(b-a))),top=Math.min(1,Math.max(y0,y1)+high);if(top<=bottom+EPS)continue;boxes.add(axis?new AxisAlignedBB(c,bottom,x0,d,top,x1):new AxisAlignedBB(x0,bottom,c,x1,top,d));}
    }}
    private static void trianglePrism(int[] data,int at,boolean skin,double scale,List<Face> faces,List<AxisAlignedBB> boxes){double[][] p=new double[6][3];boolean axis=(data[at+7]&1)!=0;double depth=data[at+6]/32.0*scale;for(int i=0;i<3;i++){double u=(short)data[at+i]/32.0,v=(short)(data[at+i]>>16)/32.0,h=data[at+3+i]/32.0;p[i]=new double[]{u,h+Math.min(0,depth),v};p[i+3]=new double[]{u,h+Math.max(0,depth),v};}double area=(p[1][0]-p[0][0])*(p[2][2]-p[0][2])-(p[2][0]-p[0][0])*(p[1][2]-p[0][2]);if(Math.abs(area)<EPS)return;if(area<0){double[] tmp=p[1];p[1]=p[2];p[2]=tmp;tmp=p[4];p[4]=p[5];p[5]=tmp;}
        List<List<double[]>> polys=new ArrayList<>();for(int[] index:new int[][]{{0,1,2},{3,5,4},{0,3,4,1},{1,4,5,2},{2,5,3,0}}){List<double[]> v=new ArrayList<>();for(int i:index){double[] q=p[i];v.add(axis?new double[]{q[2],q[1],q[0]}:q.clone());}if(axis)Collections.reverse(v);polys.add(v);}polys=clip(clip(polys,0,true),1,false);for(List<double[]> v:polys)add(faces,v,skin);
        if(boxes==null)return;
        for(int slice=0;slice<32;slice++){double lo=slice/32.0,hi=(slice+1)/32.0;List<double[]> v=new ArrayList<>(Arrays.asList(p[0],p[1],p[2]));v=clipRun(clipRun(v,lo,true),hi,false);if(v.size()<3)continue;double x=1,xx=0,z=1,zz=0,y=1e9,yy=-1e9;for(double[] q:v){x=Math.min(x,q[0]);xx=Math.max(xx,q[0]);z=Math.min(z,q[2]);zz=Math.max(zz,q[2]);y=Math.min(y,q[1]);yy=Math.max(yy,q[1]+Math.abs(depth));}y=Math.max(0,y);yy=Math.min(1,yy);if(xx>x+EPS&&zz>z+EPS&&yy>y+EPS)boxes.add(axis?new AxisAlignedBB(z,y,x,zz,yy,xx):new AxisAlignedBB(x,y,z,xx,yy,zz));}
    }
    private static List<double[]> clipRun(List<double[]> p,double edge,boolean above){List<double[]> out=new ArrayList<>();if(p.isEmpty())return out;double[] a=p.get(p.size()-1);boolean ai=above?a[0]>=edge-EPS:a[0]<=edge+EPS;for(double[] b:p){boolean bi=above?b[0]>=edge-EPS:b[0]<=edge+EPS;if(ai!=bi){double t=(edge-a[0])/(b[0]-a[0]);out.add(new double[]{edge,a[1]+t*(b[1]-a[1]),a[2]+t*(b[2]-a[2])});}if(bi)out.add(b);a=b;ai=bi;}return out;}
    private static List<List<double[]>> clip(List<List<double[]>> polys,double y,boolean above){List<List<double[]>> out=new ArrayList<>();List<double[]> cap=new ArrayList<>();for(List<double[]> polygon:polys){List<double[]> v=new ArrayList<>();double[] a=polygon.get(polygon.size()-1);boolean ai=above?a[1]>=y-EPS:a[1]<=y+EPS;for(double[] b:polygon){boolean bi=above?b[1]>=y-EPS:b[1]<=y+EPS;if(ai!=bi){double t=(y-a[1])/(b[1]-a[1]);double[] q={a[0]+t*(b[0]-a[0]),y,a[2]+t*(b[2]-a[2])};v.add(q);boolean seen=false;for(double[] n:cap)if(distance(n,q)<EPS)seen=true;if(!seen)cap.add(q);}if(bi)v.add(b);a=b;ai=bi;}if(v.size()>=3)out.add(v);}if(cap.size()>=3){double x=0,z=0;for(double[] q:cap){x+=q[0];z+=q[2];}final double cx=x/cap.size(),cz=z/cap.size();cap.sort(Comparator.comparingDouble(q->Math.atan2(q[2]-cz,q[0]-cx)));if(!above)Collections.reverse(cap);out.add(cap);}return out;}
    private static void add(List<Face> faces,List<double[]> v,boolean skin){List<double[]> p=new ArrayList<>();for(double[] q:v)if(p.isEmpty()||distance(p.get(p.size()-1),q)>EPS)p.add(q);if(p.size()>1&&distance(p.get(0),p.get(p.size()-1))<EPS)p.remove(p.size()-1);boolean change=true;while(change&&p.size()>=3){change=false;for(int i=0;i<p.size();i++){double[] n=cross(p.get((i+p.size()-1)%p.size()),p.get(i),p.get((i+1)%p.size()));if(dot(n,n)<EPS*EPS){p.remove(i);change=true;break;}}}if(p.size()<3)return;if(p.size()<=4)faces.add(new Face(p,skin));else for(int i=1;i<p.size()-1;i++)faces.add(new Face(Arrays.asList(p.get(0),p.get(i),p.get(i+1)),skin));}
    private static double distance(double[] a,double[] b){double x=a[0]-b[0],y=a[1]-b[1],z=a[2]-b[2];return x*x+y*y+z*z;}
    private static double[] cross(double[] a,double[] b,double[] c){return new double[]{(b[1]-a[1])*(c[2]-a[2])-(b[2]-a[2])*(c[1]-a[1]),(b[2]-a[2])*(c[0]-a[0])-(b[0]-a[0])*(c[2]-a[2]),(b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])};}
    private static double dot(double[] a,double[] b){return a[0]*b[0]+a[1]*b[1]+a[2]*b[2];}
    private static double triangle(double[] o,double[] d,double[] a,double[] b,double[] c){double[] e={b[0]-a[0],b[1]-a[1],b[2]-a[2]},f={c[0]-a[0],c[1]-a[1],c[2]-a[2]},p={d[1]*f[2]-d[2]*f[1],d[2]*f[0]-d[0]*f[2],d[0]*f[1]-d[1]*f[0]};double det=dot(e,p);if(Math.abs(det)<EPS)return -1;double[] t={o[0]-a[0],o[1]-a[1],o[2]-a[2]};double u=dot(t,p)/det;if(u< -EPS||u>1+EPS)return -1;double[] q={t[1]*e[2]-t[2]*e[1],t[2]*e[0]-t[0]*e[2],t[0]*e[1]-t[1]*e[0]};double v=dot(d,q)/det;if(v< -EPS||u+v>1+EPS)return -1;return dot(f,q)/det;}
}
