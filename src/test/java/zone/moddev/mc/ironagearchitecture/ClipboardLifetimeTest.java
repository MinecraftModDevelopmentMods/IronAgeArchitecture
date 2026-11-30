package zone.moddev.mc.ironagearchitecture;

import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;
import org.junit.Test;
import static org.junit.Assert.*;
import zone.moddev.mc.ironagearchitecture.roof.RoofData;

public class ClipboardLifetimeTest {
    @Test public void brokenBenchRetiresItsToolAndOldDrawingOnly(){RoofData data=new RoofData();UUID bench=UUID.randomUUID(),drawing=UUID.randomUUID(),other=UUID.randomUUID();data.retireClipboard(bench,drawing);assertTrue(data.clipboardRetired(bench,drawing));assertTrue(data.clipboardRetired(null,drawing));assertFalse(data.clipboardRetired(other,drawing));assertFalse(data.clipboardRetired(other,UUID.randomUUID()));}
    @Test public void retirementSurvivesRestartWithoutRetiringReplacementBench(){RoofData data=new RoofData();UUID old=UUID.randomUUID(),drawing=UUID.randomUUID();data.retireClipboard(old,drawing);RoofData copy=new RoofData();copy.readFromNBT(data.writeToNBT(new NBTTagCompound()));assertTrue(copy.clipboardRetired(old,drawing));assertTrue(copy.clipboardRetired(null,drawing));assertFalse(copy.clipboardRetired(UUID.randomUUID(),drawing));}
    @Test public void oldSavedDataStartsWithNoRetiredTools(){RoofData data=new RoofData();data.readFromNBT(new NBTTagCompound());assertFalse(data.clipboardRetired(UUID.randomUUID(),UUID.randomUUID()));assertFalse(data.clipboardRetired(null,null));}
}
