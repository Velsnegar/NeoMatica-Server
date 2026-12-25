package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.config.*;import net.minecraft.core.*;
/** The preview with half transparent blocks, and leaving to another dimension and back. */
public class QaAlpha extends QaSoak{
  static void go()throws Exception{rt=c(()->Thread.currentThread().threadId());c(()->{m.options.enableVsync().set(false);m.options.framerateLimit().set(260);m.getWindow().updateVsync(false);m.options.renderDistance().set(12);ClientConfig.RENDER_DISTANCE.set(8);ClientConfig.HIGHLIGHT.set(true);ClientConfig.ALPHA_ENABLED.set(true);ClientConfig.ALPHA.set(0.5);ClientSchematic.unload();return 0;});cmd("gamemode creative");cmd("tp @s 60153.5 195 60148.5");w(9000);views0();
    load("Montanha.litematic");c(()->{ClientSchematic.get().setOrigin(O);return 0;});turn0();views(8);cam=()->at(150,95,143,200,25);w(9000);QaExtra.shot("alpha");cam=null;
    log("PERF overworld {}",objects());cmd("execute in minecraft:the_nether run tp @s 100 90 100");w(9000);log("PERF nether, schematic here {} {}",c(()->ClientSchematic.get().isHere()),objects());fps("in the nether",3000,()->{});
    cmd("execute in minecraft:overworld run tp @s 60153.5 195 60148.5");w(9000);cam=()->at(150,95,143,45,15);w(3000);cam=null;log("PERF back, schematic here {} {}",c(()->ClientSchematic.get().isHere()),objects());fps("back",4000,()->at(150,95,143,45,15));c(()->{ClientConfig.ALPHA_ENABLED.set(false);ClientConfig.ALPHA.set(1.0);ClientSchematic.unload();return 0;});log("PERF end");}
}
