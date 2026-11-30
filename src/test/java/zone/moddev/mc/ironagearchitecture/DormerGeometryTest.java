package zone.moddev.mc.ironagearchitecture;

import java.util.*;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.junit.Test;
import static org.junit.Assert.*;
import zone.moddev.mc.ironagearchitecture.roof.*;

public class DormerGeometryTest {
    @Test public void existingSavedRoofHasNoTimberInfillOverlap() throws Exception {
        String fixture=System.getenv("IAA_ROOF_FIXTURE");
        org.junit.Assume.assumeTrue("Optional read-only saved-roof fixture",fixture!=null);
        net.minecraft.nbt.NBTTagCompound root;
        try(java.io.InputStream in=java.nio.file.Files.newInputStream(java.nio.file.Paths.get(fixture))){root=net.minecraft.nbt.CompressedStreamTools.readCompressed(in);}
        net.minecraft.nbt.NBTTagList cells=root.getTagList("cells",10);
        int checked=0,previousOverlaps=0;
        for(int i=0;i<cells.tagCount();i++){
            RoofCell cell=RoofCell.read(cells.getCompoundTagAt(i));
            List<RoofMeshes.Face> faces=RoofMeshes.get(cell,0).faces;
            List<RoofPart> walls=new ArrayList<>(),beams=new ArrayList<>();
            for(RoofPart p:cell.parts){if(p.kind==RoofPart.WALL)walls.add(p);if(p.kind==RoofPart.TIMBER)beams.add(p);}
            for(RoofMeshes.Face wall:RoofMeshes.get(new RoofCell(cell.plan,cell.owner,walls,Collections.emptyList()),0).faces)
                for(RoofMeshes.Face beam:RoofMeshes.get(new RoofCell(cell.plan,cell.owner,beams,Collections.emptyList()),0).faces)
                    if(overlaps(wall,beam))previousOverlaps++;
            for(RoofMeshes.Face wall:faces)if(wall.kind==RoofPart.WALL&&!internal(wall,faces)){
                checked++;
                for(RoofMeshes.Face timber:faces)if(timber.kind==RoofPart.TIMBER)
                    assertFalse("Saved infill shares a timber face: "+cell.owner,overlaps(wall,timber));
            }
        }
        assertTrue("saved walls were checked",checked>0);
        assertTrue("fixture reproduces the original overlap",previousOverlaps>0);
        System.out.println("Existing roof: "+cells.tagCount()+" saved profiles, "+checked+" wall faces checked; "+previousOverlaps+" original overlapping pairs removed.");
    }

    @Test public void exposedTimberAndDormerInfillHaveNoOverlappingCoplanarFaces() {
        for(boolean alongX:new boolean[]{false,true})for(int type:new int[]{RoofFeature.GABLE,RoofFeature.SHED})for(int frame=0;frame<3;frame++)for(int pitch=0;pitch<3;pitch++){
            // A shed's 1:2 covering cannot meet a main roof with the same pitch.
            if(type==RoofFeature.SHED&&pitch==0)continue;
            RoofPlan plan=new RoofPlan();
            plan.minX=plan.minZ=0;plan.maxX=alongX?8:13;plan.maxZ=alongX?13:8;
            plan.floorY=64;plan.pitch=pitch;plan.frame=frame;plan.alongX=alongX;
            plan.gableFill[0]=plan.gableFill[1]=5;
            for(int side=0;side<2;side++){
                RoofFeature feature=new RoofFeature();
                feature.id=side+1;feature.type=type;feature.u=side==0?1:12;feature.v=4;
                if(pitch==0)feature.width=1;
                plan.features.add(feature);
            }
            RoofPlanner.solve(plan);
            assertTrue(plan.error,plan.valid());
            for(Map.Entry<Long,RoofCell> cell:plan.cells.entrySet()){
                List<RoofMeshes.Face> faces=RoofMeshes.get(cell.getValue(),0).faces;
                for(RoofMeshes.Face wall:faces)if(wall.kind==RoofPart.WALL){
                    if(internal(wall,faces))continue;
                    for(RoofMeshes.Face timber:faces)if(timber.kind==RoofPart.TIMBER){
                        assertFalse("coplanar timber and infill at "+BlockPos.fromLong(cell.getKey())+
                                " wall="+cell.getValue().parts.get(wall.partIndex).id+Arrays.deepToString(wall.vertices)+
                                " timber="+cell.getValue().parts.get(timber.partIndex).id+Arrays.deepToString(timber.vertices),
                                overlaps(wall,timber));
                    }
                }
            }
        }
    }

    private static boolean internal(RoofMeshes.Face face,List<RoofMeshes.Face> faces) {
        for(RoofMeshes.Face other:faces){
            if(other==face||other.partIndex!=face.partIndex||other.vertices.length!=face.vertices.length)continue;
            double direction=0;
            for(int axis=0;axis<3;axis++)direction+=face.normal[axis]*other.normal[axis];
            if(direction>-.999999)continue;
            boolean same=true;
            for(double[] vertex:face.vertices){
                boolean found=false;
                for(double[] point:other.vertices)found|=Arrays.equals(vertex,point);
                same&=found;
            }
            if(same)return true;
        }
        return false;
    }

    private static boolean overlaps(RoofMeshes.Face a,RoofMeshes.Face b) {
        double parallel=0,plane=0;
        int axis=0;
        for(int i=0;i<3;i++){
            parallel+=a.normal[i]*b.normal[i];
            plane+=a.normal[i]*(b.vertices[0][i]-a.vertices[0][i]);
            if(Math.abs(a.normal[i])>Math.abs(a.normal[axis]))axis=i;
        }
        if(Math.abs(parallel)<1-1e-8||Math.abs(plane)>1e-8)return false;
        int x=(axis+1)%3,y=(axis+2)%3;
        List<double[]> polygon=new ArrayList<>(Arrays.asList(a.vertices));
        double cx=0,cy=0;
        for(double[] point:b.vertices){cx+=point[x]/b.vertices.length;cy+=point[y]/b.vertices.length;}
        for(int i=0;i<b.vertices.length&&!polygon.isEmpty();i++){
            double[] start=b.vertices[i],end=b.vertices[(i+1)%b.vertices.length];
            double ex=end[x]-start[x],ey=end[y]-start[y];
            double sign=Math.signum(ex*(cy-start[y])-ey*(cx-start[x]));
            List<double[]> clipped=new ArrayList<>();
            double[] previous=polygon.get(polygon.size()-1);
            double before=sign*(ex*(previous[y]-start[y])-ey*(previous[x]-start[x]));
            for(double[] current:polygon){
                double after=sign*(ex*(current[y]-start[y])-ey*(current[x]-start[x]));
                if((before>0)!=(after>0)){
                    double t=before/(before-after);
                    double[] point=new double[3];
                    for(int j=0;j<3;j++)point[j]=previous[j]+t*(current[j]-previous[j]);
                    clipped.add(point);
                }
                if(after>=0)clipped.add(current);
                previous=current;before=after;
            }
            polygon=clipped;
        }
        double area=0;
        for(int i=0;i<polygon.size();i++){
            double[] p=polygon.get(i),q=polygon.get((i+1)%polygon.size());
            area+=p[x]*q[y]-q[x]*p[y];
        }
        return Math.abs(area)>1e-8;
    }

    @Test public void dormerFrontSupportsFullDepthWindowsOnBothRoofSides() {
        for(boolean alongX:new boolean[]{false,true})for(boolean left:new boolean[]{false,true})
        for(int type:new int[]{RoofFeature.GABLE,RoofFeature.SHED}){
            RoofPlan plan=new RoofPlan();
            plan.minX=plan.minZ=0;plan.maxX=plan.maxZ=13;
            plan.floorY=64;plan.pitch=1;plan.alongX=alongX;
            RoofFeature feature=new RoofFeature();
            feature.id=1;feature.type=type;feature.u=left?1:12;feature.v=4;
            plan.features.add(feature);
            RoofPlanner.solve(plan);
            assertTrue(plan.error,plan.valid());
            int walls=0;
            for(Map.Entry<Long,RoofCell> entry:plan.cells.entrySet()){
                BlockPos at=BlockPos.fromLong(entry.getKey());
                if(RoofDesignPlanner.u(plan,at)!=feature.u)continue;
                for(RoofPart part:entry.getValue().parts)if(part.kind==RoofPart.WALL){
                    for(int i=0;i<part.data.length;i+=8){
                        // The across-wall flag swaps its axes back to the dormer front.
                        if((part.data[i+7]&1)==(alongX?0:1)){
                            assertEquals(1,part.data[i+2]);
                            assertEquals(31,part.data[i+3]);
                            walls++;
                        }
                    }
                }
            }
            assertTrue("dormer front walls",walls>0);
            for(RoofCell cell:plan.cells.values())for(RoofWindow window:cell.windows){
                assertTrue(window.vertical);
                assertEquals(left?(alongX?EnumFacing.NORTH:EnumFacing.WEST):
                        (alongX?EnumFacing.SOUTH:EnumFacing.EAST),window.facing);
            }
        }
    }
}
