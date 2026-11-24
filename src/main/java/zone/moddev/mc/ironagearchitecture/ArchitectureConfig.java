package zone.moddev.mc.ironagearchitecture;

import java.io.File;
import net.minecraftforge.common.config.Configuration;

/** Complete content-family switches. Framed panels require the cob family. */
public final class ArchitectureConfig {
    public static boolean roofSnow=true,roofIcicles=true,roofSlides=true;
    public static int snowAccumulateSeconds=150,snowMeltSeconds=150,snowMaxLayers=8;
    public static boolean cob, smartCob, frames, thatch, slate, windows, clayTiles, fireplaces, architectsWorkbench;
    public static BuildingMode buildingMode = BuildingMode.AUTOMATIC;
    public static boolean retainLegacyWallIds;
    public static boolean retainLegacyThatchIds;
    public static boolean registerManualWalls() { return buildingMode.manual() || retainLegacyWallIds; }
    public static boolean registerManualThatch() { return buildingMode.manual() || retainLegacyThatchIds; }
    public static EraSelection survivalEras=EraSelection.parse("all");
    private ArchitectureConfig() { }
    public static void load(File file) {
        boolean existingConfig = file.isFile();
        Configuration config = new Configuration(file);
        config.load();
        cob = config.getBoolean("cob", "blocks", true, "Raw and limewashed cob blocks, stairs and slabs.");
        smartCob=config.getBoolean("smartCob","blocks",true,"Rounded smart cob walls; requires cob. Keeps its block ID in Manual mode so saved walls remain readable.")&&cob;
        frames = config.getBoolean("timberFrames", "blocks", true, "All six timber frames; also requires cob.") && cob;
        windows = config.getBoolean("leadedWindows", "blocks", true, "Openable leaded windows; requires timberFrames and cob.") && frames;
        thatch = config.getBoolean("thatch", "blocks", true, "Smart thatch and the original slopes and ridge caps.");
        slate = config.getBoolean("slate", "blocks", true, "Crafted slate slopes and ridge caps.");
        clayTiles = config.getBoolean("clayTiles", "blocks", true, "Clay tile roofs, ridge caps and hanging tiles.");
        fireplaces = config.getBoolean("fireplaces", "blocks", true, "Hearths, fireboxes, surrounds and chimney parts.");
        architectsWorkbench=config.getBoolean("architectsWorkbench","blocks",true,"Architect's workbench, roof frames and full attic floors. Independent of cob and timber walls; keep enabled for worlds with these frames.");
        net.minecraftforge.common.config.Property eras=config.get("recipes","survivalEras",new String[]{"all"},
            "Allowed survival palettes: all, iron_age, late_medieval_tudor. Select one or more IDs. An empty list disables Architecture recipes. Shared materials stay craftable when any selected era uses them. Does not hide creative items or remove existing blocks. Restart required.");
        eras.setRequiresMcRestart(true);
        survivalEras=EraSelection.parse(eras.getStringList());
        for(String unknown:survivalEras.unknown) org.apache.logging.log4j.LogManager.getLogger("IronAgeArchitecture").warn("Ignoring unknown survival era '{}'. Valid IDs: iron_age, late_medieval_tudor, all",unknown);
        net.minecraftforge.common.config.Property mode = config.get("building", "mode", "automatic",
            "Building mode: automatic, hybrid or manual. Automatic uses smart walls and thatch. Legacy wall and thatch IDs have separate compatibility settings. Match the server settings. Restart required.");
        mode.setRequiresMcRestart(true);
        buildingMode = BuildingMode.parse(mode.getString());
        net.minecraftforge.common.config.Property legacy = config.get("building", "retainLegacyWallIds", existingConfig,
            "Keep the older manual wall and separate smart-corner IDs when loading existing worlds. Enabled when upgrading an existing config. New installations default to false to save block IDs. Do not turn this off for a world containing those blocks. Match the server settings. Restart required.");
        legacy.setRequiresMcRestart(true);
        retainLegacyWallIds = legacy.getBoolean();
        net.minecraftforge.common.config.Property legacyThatch=config.get("building","retainLegacyThatchIds",existingConfig,
            "Keep the original thatch slope and ridge IDs for existing roofs. Existing configs default to true; fresh Automatic setups omit them. Do not disable for worlds containing those pieces. Match the server settings. Restart required.");
        legacyThatch.setRequiresMcRestart(true);retainLegacyThatchIds=legacyThatch.getBoolean();
        roofSnow=config.getBoolean("roofSnow","weather",true,"Snow follows Architecture roof surfaces. The hidden snow ID remains registered when disabled.");
        roofIcicles=config.getBoolean("icicles","weather",true,"Decorative icicles beneath snowy roof edges.");
        roofSlides=config.getBoolean("snowSlides","weather",true,"Occasional harmless slides onto clear supported ground.");
        snowAccumulateSeconds=config.getInt("accumulationSeconds","weather",150,10,3600,"Seconds of loaded snowfall per eighth-block stage; frosting begins after about a minute.");
        snowMeltSeconds=config.getInt("meltSeconds","weather",150,10,3600,"Seconds of loaded warm conditions or strong block light per melting stage.");
        snowMaxLayers=config.getInt("maxSnowLayers","weather",8,1,8,"Maximum snow depth in eighths of a block.");
        if (config.hasChanged()) config.save();
    }
}
