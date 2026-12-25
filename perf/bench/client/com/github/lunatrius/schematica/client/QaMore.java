package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.*;import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.station.*;
import net.minecraft.core.*;import net.minecraft.world.item.*;import java.util.*;
/** Many prints on the screen, and the tool with the large schematic. */
public class QaMore extends QaPerf{
  static void open()throws Exception{rt=c(()->Thread.currentThread().threadId());c(()->{ClientConfig.RENDER_DISTANCE.set(8);return 0;});cmd("gamemode creative");cmd("tp @s 60153.5 195 60148.5");w(6000);load("Montanha.litematic");c(()->{ClientSchematic.get().setOrigin(O);return 0;});cam=()->at(150,95,143,45,15);w(8000);for(int i=0;i<3;i++){final int k=i;act("materials screen, time "+(i+1),()->{m.setScreen(new com.github.lunatrius.schematica.client.gui.MaterialsScreen());return 0;});w(1500);c(()->{m.setScreen(null);return 0;});w(500);}act("control screen",()->{m.setScreen(new com.github.lunatrius.schematica.client.gui.ControlScreen());return 0;});c(()->{m.setScreen(null);return 0;});log("PERF end");}
  static void go()throws Exception{rt=c(()->Thread.currentThread().threadId());c(()->{m.options.enableVsync().set(false);m.options.framerateLimit().set(260);m.getWindow().updateVsync(false);m.options.renderDistance().set(12);ClientConfig.RENDER_DISTANCE.set(8);ClientSchematic.unload();return 0;});
    cmd("gamemode creative");cmd("clear");cmd("tp @s 60153.5 195 60148.5");w(9000);Runnable cam=()->at(150,95,143,45,15);fps("nothing",4000,cam);
    for(int n:new int[]{1,10,50}){final int k=n;int[] t={0};fps(n+" print frames",5000,()->{cam.run();if(t[0]++%20==0)for(int i=0;i<k;i++)StationNetwork.frameHandler.accept(new StationNetwork.Frame(O.offset(i,0,0),O.offset(60+i%10*12,60,150+i/10*14),new Vec3i(9,20,9),Skin.values()[0],O.offset(62+i%10*12+t[0]/20%5,70,152+i/10*14),20));});w(4000);}
    load("Montanha.litematic");c(()->{ClientSchematic.get().setOrigin(O);return 0;});QaPerf.cam=cam;w(9000);fps("schematic, empty hand",5000,cam);c(()->{m.player.getInventory().setItem(m.player.getInventory().selected,new ItemStack(Items.STICK));return 0;});
    for(int i=0;i<2;i++){fps("schematic, tool in "+ToolHandler.getMode(),5000,cam);c(()->{ToolHandler.scroll(1,true,false,false);return 0;});}
    act("wheel ten times: move",()->{for(int i=0;i<10;i++)ClientSchematic.get().setOrigin(O.above(i));return 0;});act("five changes at once",()->{var p=ClientSchematic.get();for(int i=0;i<3;i++)p.rotate();p.mirror(Direction.Axis.X);p.mirror(Direction.Axis.Y);return 0;});
    log("PERF after five changes: size {} origin {}",c(()->ClientSchematic.get().getSchematic().getSize()),c(()->ClientSchematic.get().getOrigin()));
    c(()->{ClientSchematic.get().rotate();ClientSchematic.unload();return 0;});w(3000);log("PERF unloaded while turning: {}",c(()->ClientSchematic.get()==null));
    load("Montanha.litematic");c(()->{ClientSchematic.get().rotate();m.level.disconnect();m.disconnect();return 0;});w(4000);log("PERF left the world while turning: level {} schematic {}",m.level==null,ClientSchematic.get()==null);log("PERF end");}
}
