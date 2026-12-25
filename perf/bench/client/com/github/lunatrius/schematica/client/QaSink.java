package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.schematic.*;import net.minecraft.core.*;import net.minecraft.world.item.*;import net.minecraft.world.phys.*;
import net.neoforged.bus.api.EventPriority;import net.neoforged.neoforge.client.event.InputEvent;import net.neoforged.neoforge.common.NeoForge;
public class QaSink extends QaMirror{
  static String axis(Schematic a,Schematic b){for(var x:Direction.Axis.values())if(diff(SchematicTransform.mirror(a,x),b).isEmpty())return x.getName();return diff(a,b).isEmpty()?"nothing":"other";}
  static void go()throws Exception{NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,(InputEvent.MouseScrollingEvent e)->{if(shift&&ToolHandler.isActive()&&ToolHandler.scroll(e.getScrollDeltaY(),false,false,true))e.setCanceled(true);});
    cmd("gamemode creative");cmd("effect clear @s");cmd("tp @s 52000 120 52000");c(()->{m.player.getAbilities().flying=true;m.player.onUpdateAbilities();return 0;});w(3000);cmd("clear");cmd("give @s schematica:wrench");cmd("fill 51990 99 51990 52015 99 52015 grass_block");cmd("fill 51990 100 51990 52015 112 52015 air");
    c(()->{ClientSchematic.unload();ClientSchematic.load(java.nio.file.Path.of("t2.nbt"));return 0;});for(int i=0;i<100&&ClientSchematic.get()==null;i++)w(100);
    c(()->{for(int i=0;i<9;i++)if(m.player.getInventory().getItem(i).is(Items.STICK))m.player.getInventory().selected=i;mode(ToolHandler.Mode.MOVE_SCHEMATIC);ClientSchematic.get().setOrigin(new BlockPos(52000,100,52000));return 0;});
    double[][] eyes={{2.5,6,-1.5},{2.5,8,-4},{2.5,5,2.5},{2.5,1.62,-4},{-3,7,2.5}};
    for(double[] e:eyes)for(int hold:new int[]{0,300,700,1500}){c(()->{for(int i=0;i<9;i++)if(m.player.getInventory().getItem(i).is(Items.STICK))m.player.getInventory().selected=i;m.player.getAbilities().flying=e[1]>2;m.player.setDeltaMovement(Vec3.ZERO);aim(new Vec3(52000+e[0],100+e[1],52000+e[2]),new Vec3(52002.5,e[1]<3?101.5:103,52002.4));return 0;});w(100);var y0=c(()->m.player.getEyeY());
      var before=c(()->ClientSchematic.get().getSchematic());c(()->{m.options.keyShift.setDown(true);return 0;});w(hold);c(()->{shift=true;wheel(1);shift=false;m.options.keyShift.setDown(false);return 0;});var after=c(()->ClientSchematic.get().getSchematic());
      log("eye "+java.util.Arrays.toString(e)+" shift held "+hold+" ms: sank "+Math.round((y0-c(()->m.player.getEyeY()))*10)/10.0+", mirrored "+axis(before,after));}
    c(()->{m.player.getAbilities().flying=true;aim(new Vec3(52002.5,106,51997),new Vec3(52002.5,103,52002.4));return 0;});shot("sink1");
    var y1=c(()->m.player.getEyeY());c(()->{m.options.keyShift.setDown(true);return 0;});w(3500);log("held 3.5 s sank "+(y1-c(()->m.player.getEyeY())));c(()->{m.options.keyShift.setDown(false);m.setScreen(new com.github.lunatrius.schematica.client.gui.ControlScreen());return 0;});shot("sink2");
    var b4=c(()->ClientSchematic.get().getSchematic());c(()->{for(var x:m.screen.children())if(x instanceof net.minecraft.client.gui.components.AbstractButton q&&(q.getMessage().getString().equals("Inverter")))q.onPress();return 0;});log("button mirrored "+axis(b4,c(()->ClientSchematic.get().getSchematic())));shot("sink3");c(()->{m.setScreen(null);return 0;});
  }}
