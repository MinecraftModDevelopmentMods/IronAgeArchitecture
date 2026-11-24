package zone.moddev.mc.ironagearchitecture.client;

import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.*;
import net.minecraft.util.*;
import net.minecraftforge.client.model.pipeline.UnpackedBakedQuad;
import net.minecraftforge.common.property.IExtendedBlockState;
import zone.moddev.mc.ironagearchitecture.weather.*;

/** Adds immutable snow fragments to existing chunk models; never surveys a roof. */
public final class SnowBakedModel implements IBakedModel {
    private final IBakedModel base;
    private static final Map<SnowMesh,List<BakedQuad>> CACHE=Collections.synchronizedMap(new LinkedHashMap<SnowMesh,List<BakedQuad>>(128,.75f,true){@Override protected boolean removeEldestEntry(Map.Entry<SnowMesh,List<BakedQuad>> e){return size()>256;}});
    public SnowBakedModel(IBakedModel base){this.base=base;}
    public static void clear(){CACHE.clear();}
    private static List<BakedQuad> bake(SnowMesh mesh){List<BakedQuad> cached=CACHE.get(mesh);if(cached!=null)return cached;TextureAtlasSprite sprite=Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(mesh.frosting?"ironagearchitecture:blocks/snow_frost":"minecraft:blocks/snow");List<BakedQuad> out=new ArrayList<>();for(double[][] face:mesh.faces){if(face.length<=4)add(out,face,sprite);else for(int i=1;i+1<face.length;i++)add(out,new double[][]{face[0],face[i],face[i+1]},sprite);}cached=Collections.unmodifiableList(out);CACHE.put(mesh,cached);return cached;}
    private static void add(List<BakedQuad> out,double[][] face,TextureAtlasSprite sprite){double[] n=SnowMesh.normal(face);if(n==null)return;VertexFormat format=DefaultVertexFormats.ITEM;UnpackedBakedQuad.Builder builder=new UnpackedBakedQuad.Builder(format);builder.setTexture(sprite);builder.setApplyDiffuseLighting(false);builder.setQuadOrientation(EnumFacing.getFacingFromVector((float)n[0],(float)n[1],(float)n[2]));float shade=(float)(.6*n[0]*n[0]+(n[1]>0?1:.5)*n[1]*n[1]+.8*n[2]*n[2]);for(int i=0;i<4;i++){double[] p=face[Math.min(i,face.length-1)];double u=Math.abs(n[0])>.8?p[2]:p[0],v=Math.abs(n[1])>.1?p[2]:p[1];float tu=sprite.getInterpolatedU(.008+15.984*u),tv=sprite.getInterpolatedV(.008+15.984*v);for(int e=0;e<format.getElementCount();e++)switch(format.getElement(e).getUsage()){case POSITION:builder.put(e,(float)p[0],(float)p[1],(float)p[2],1);break;case COLOR:builder.put(e,shade,shade,shade,1);break;case NORMAL:builder.put(e,(float)n[0],(float)n[1],(float)n[2],0);break;case UV:builder.put(e,tu,tv,0,1);break;default:builder.put(e);break;}}out.add(builder.build());}
    @Override public List<BakedQuad> getQuads(@Nullable IBlockState s,@Nullable EnumFacing side,long seed){net.minecraft.util.BlockRenderLayer layer=net.minecraftforge.client.MinecraftForgeClient.getRenderLayer();List<BakedQuad> original=layer==BlockRenderLayer.CUTOUT_MIPPED?Collections.emptyList():base.getQuads(s,side,seed);if(side!=null||!(s instanceof IExtendedBlockState))return original;if(layer!=null&&layer!=BlockRenderLayer.SOLID&&layer!=BlockRenderLayer.CUTOUT_MIPPED)return original;IExtendedBlockState state=(IExtendedBlockState)s;if(!state.getUnlistedProperties().containsKey(SnowView.PROPERTY))return original;SnowView view=state.getValue(SnowView.PROPERTY);if(view==null||view.pieces.isEmpty())return original;List<BakedQuad> out=new ArrayList<>(original);for(SnowView.Piece p:view.pieces){SnowMesh m=p.mesh();if(layer==null||(m.frosting?layer==BlockRenderLayer.CUTOUT_MIPPED:layer==BlockRenderLayer.SOLID))out.addAll(bake(m));}return out;}
    @Override public boolean isAmbientOcclusion(){return false;}@Override public boolean isGui3d(){return base.isGui3d();}@Override public boolean isBuiltInRenderer(){return false;}@Override public TextureAtlasSprite getParticleTexture(){return base.getParticleTexture();}@Override public ItemCameraTransforms getItemCameraTransforms(){return base.getItemCameraTransforms();}@Override public ItemOverrideList getOverrides(){return base.getOverrides();}
}
