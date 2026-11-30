package zone.moddev.mc.ironagearchitecture;

/** Keeps client model classes off dedicated servers. */
public class CommonProxy {
    public zone.moddev.mc.ironagearchitecture.weather.SnowView snowView(net.minecraft.world.IBlockAccess access,net.minecraft.util.math.BlockPos pos){return access instanceof net.minecraft.world.World?zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.view((net.minecraft.world.World)access,pos):zone.moddev.mc.ironagearchitecture.weather.SnowView.EMPTY;}
    public void snowSnapshot(zone.moddev.mc.ironagearchitecture.weather.SnowNetwork.Snapshot packet){}
    public void clipboardScreen(net.minecraft.item.ItemStack stack){}
    public boolean clipboardPoint(net.minecraft.item.ItemStack stack,net.minecraft.entity.player.EntityPlayer player){return false;}
    public zone.moddev.mc.ironagearchitecture.roof.RoofCell roofCell(net.minecraft.world.IBlockAccess access,net.minecraft.util.math.BlockPos pos){return access instanceof net.minecraft.world.World?zone.moddev.mc.ironagearchitecture.roof.RoofData.get((net.minecraft.world.World)access).at((net.minecraft.world.World)access,pos):null;}
    public Object roofGui(net.minecraft.entity.player.EntityPlayer player,zone.moddev.mc.ironagearchitecture.roof.ArchitectWorkbench.Desk desk){return null;}
    public void roofReply(zone.moddev.mc.ironagearchitecture.roof.RoofNetwork.Reply r){}
    public void roofSnapshot(zone.moddev.mc.ironagearchitecture.roof.RoofNetwork.Snapshot r){}
    public zone.moddev.mc.ironagearchitecture.block.SmartCobProfile cobProfile(net.minecraft.world.IBlockAccess access,net.minecraft.util.math.BlockPos pos) {
        return access instanceof net.minecraft.world.World?zone.moddev.mc.ironagearchitecture.block.SmartCobData.get((net.minecraft.world.World)access).profile(pos):zone.moddev.mc.ironagearchitecture.block.SmartCobProfile.SQUARE;
    }
    public void cobSnapshot(SmartCobNetwork.Packet packet) { }
    public int smartLayout(net.minecraft.world.IBlockAccess access,net.minecraft.util.math.BlockPos pos) {
        if(access instanceof net.minecraft.world.World)
            return zone.moddev.mc.ironagearchitecture.block.SmartWallData.get((net.minecraft.world.World)access).code(pos);
        return 0;
    }
    public void smartSnapshot(SmartWallNetwork.Packet packet) { }
    public void preInit() {
        zone.moddev.mc.ironagearchitecture.weather.SnowNetwork.register();
        zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.Events snow=new zone.moddev.mc.ironagearchitecture.weather.SnowRuntime.Events();net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(snow);net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(snow);
        if(ArchitectureConfig.architectsWorkbench){zone.moddev.mc.ironagearchitecture.roof.RoofNetwork.register();zone.moddev.mc.ironagearchitecture.roof.RoofWindowController.Events windows=new zone.moddev.mc.ironagearchitecture.roof.RoofWindowController.Events();net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(windows);net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(windows);net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new zone.moddev.mc.ironagearchitecture.roof.RoofData.Events());net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new zone.moddev.mc.ironagearchitecture.roof.RoofConstruction.Events());}
        net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(new LegacyHandshakeGuard());
        zone.moddev.mc.ironagearchitecture.block.SmartChunkWork chunkWork=new zone.moddev.mc.ironagearchitecture.block.SmartChunkWork();net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(chunkWork);net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(chunkWork);
        zone.moddev.mc.ironagearchitecture.block.ThatchGeometry.mesh(zone.moddev.mc.ironagearchitecture.block.ThatchShape.of(zone.moddev.mc.ironagearchitecture.block.ThatchForm.FLAT,net.minecraft.util.EnumFacing.NORTH));
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new zone.moddev.mc.ironagearchitecture.block.SmartThatchEvents());
        SmartCobNetwork.register();
        zone.moddev.mc.ironagearchitecture.block.SmartCobEvents cob=new zone.moddev.mc.ironagearchitecture.block.SmartCobEvents();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(cob);
        net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(cob);
        SmartWallNetwork.register();
        zone.moddev.mc.ironagearchitecture.block.SmartWallEvents smart=new zone.moddev.mc.ironagearchitecture.block.SmartWallEvents();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(smart);
        net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(smart);
        zone.moddev.mc.ironagearchitecture.block.WindowEvents events=new zone.moddev.mc.ironagearchitecture.block.WindowEvents();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(events);
        net.minecraftforge.fml.common.FMLCommonHandler.instance().bus().register(events);
    }
}
