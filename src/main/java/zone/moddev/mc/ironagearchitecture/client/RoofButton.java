package zone.moddev.mc.ironagearchitecture.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;

/** Vanilla's texture assumes twenty pixels; these compact controls draw complete borders. */
public final class RoofButton extends GuiButton {
    public RoofButton(int id,int x,int y,int width,int height,String label){super(id,x,y,width,height,label);}
    @Override public void drawButton(Minecraft mc,int mouseX,int mouseY){if(!visible)return;hovered=mouseX>=xPosition&&mouseY>=yPosition&&mouseX<xPosition+width&&mouseY<yPosition+height;int fill=!enabled?0xff484848:hovered?0xff7f84a8:0xff777777;
        drawRect(xPosition,yPosition,xPosition+width,yPosition+height,0xff171717);drawRect(xPosition+1,yPosition+1,xPosition+width-1,yPosition+height-1,fill);drawRect(xPosition+1,yPosition+1,xPosition+width-1,yPosition+2,!enabled?0xff606060:0xffb7b7b7);drawRect(xPosition+1,yPosition+1,xPosition+2,yPosition+height-1,!enabled?0xff606060:0xffb7b7b7);
        drawCenteredString(mc.fontRendererObj,mc.fontRendererObj.trimStringToWidth(displayString,width-8),xPosition+width/2,yPosition+(height-8)/2,!enabled?0xffa0a0a0:hovered?0xffffffaa:0xffe0e0e0);mouseDragged(mc,mouseX,mouseY);
    }
}
