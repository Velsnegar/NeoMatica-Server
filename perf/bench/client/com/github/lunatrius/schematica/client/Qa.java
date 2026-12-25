package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.Schematica;
import com.github.lunatrius.schematica.client.gui.*;
import com.github.lunatrius.schematica.client.printer.*;
import com.github.lunatrius.schematica.client.render.*;
import com.github.lunatrius.schematica.config.*;
import com.github.lunatrius.schematica.schematic.*;
import com.github.lunatrius.schematica.supply.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import java.lang.reflect.*;import java.nio.file.*;import java.util.*;import java.util.concurrent.*;
@EventBusSubscriber(modid="schematica",value=Dist.CLIENT)
public class Qa {
  static final Minecraft m=Minecraft.getInstance();static boolean started;static volatile boolean claim,noplace;
  static void log(String s,Object... a){Schematica.LOGGER.info("QA "+s,a);}
  @SubscribeEvent static void tick(ClientTickEvent.Post e){if(!started&&System.getenv("QA")!=null&&System.getenv("QA").startsWith("A")&&m.player!=null&&m.level!=null){started=true;var t=new Thread(()->{try{if("AF9".equals(System.getenv("QA")))QaExtra.go();else if("AF1".equals(System.getenv("QA")))QaAlpha.go();else if("AF2".equals(System.getenv("QA")))QaPaste.go();else if("AF4".equals(System.getenv("QA")))QaJoin.go();else if("AF5".equals(System.getenv("QA")))QaSoak.go();else if("AF6".equals(System.getenv("QA")))QaMore.open();else if("AF7".equals(System.getenv("QA")))QaMore.go();else if("AF8".equals(System.getenv("QA")))QaPerf.go(8);else if("AF16".equals(System.getenv("QA")))QaPerf.go(16);else if("AE".equals(System.getenv("QA")))QaErase.go();else if("AL".equals(System.getenv("QA")))QaStation.log("SCROLL LOADED");else if("AH1".equals(System.getenv("QA")))QaHitch.go1();else if("AH2".equals(System.getenv("QA")))QaHitch.go2();else if("AH3".equals(System.getenv("QA")))QaHitch.go3();else if("AW".equals(System.getenv("QA")))QaWet.go();else if("AN1".equals(System.getenv("QA")))QaNew.one();else if("AN2".equals(System.getenv("QA")))QaNew.two();else if("AN3".equals(System.getenv("QA")))QaNew.three();else if("AP1".equals(System.getenv("QA")))QaStation.go();else if("AP7".equals(System.getenv("QA")))QaStation.look();else if("AP8".equals(System.getenv("QA")))QaStation.iron();else if("AX1".equals(System.getenv("QA")))QaAttack.part1();else if("AX2".equals(System.getenv("QA")))QaAttack.part2();else if("AX4".equals(System.getenv("QA")))QaAttack.crash();else if("AX5".equals(System.getenv("QA")))QaAttack.after();else if("AX3".equals(System.getenv("QA")))QaAttack.part3();else if("AP3".equals(System.getenv("QA")))QaStation.rest();else if("AP4".equals(System.getenv("QA")))QaStation.leave();else if("AP5".equals(System.getenv("QA")))QaStation.back();else if("AP6".equals(System.getenv("QA")))QaStation.create();else if("AP2".equals(System.getenv("QA")))QaStation.more();else if("AK".equals(System.getenv("QA")))QaSink.go();else if("AM".equals(System.getenv("QA")))QaMirror.suite(false);else if("AS".equals(System.getenv("QA")))QaScroll.suite(false);else run();}catch(Throwable x){log("HARNESS FAILED {}",x.toString());Schematica.LOGGER.error("QA",x);}log("END");m.execute(m::stop);},"QA");t.setDaemon(true);t.start();}}
  @SubscribeEvent static void br(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent e){if(claim)e.setCanceled(true);}
  @SubscribeEvent static void rc(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent e){if((claim||noplace)&&!((Level)e.getLevel()).isClientSide())e.setCanceled(true);}
  static <T> T c(Callable<T> x){return m.submit(()->{try{return x.call();}catch(Exception e){throw new CompletionException(e);}}).join();}
  static <T> T s(Callable<T> x){return m.getSingleplayerServer().submit(()->{try{return x.call();}catch(Exception e){throw new CompletionException(e);}}).join();}
  static void w(int ms)throws Exception{Thread.sleep(ms);}
  static void cmd(String x)throws Exception{c(()->{m.player.connection.sendCommand(x);return 0;});w(150);}
  static Object f(Class<?> k,String n,Object o)throws Exception{var f=k.getDeclaredField(n);f.setAccessible(true);return f.get(o);}
  static Object call(Class<?> k,String n,Class<?>[] t,Object... a)throws Exception{var x=k.getDeclaredMethod(n,t);x.setAccessible(true);return x.invoke(null,a);}
  static Path dir(){return ClientConfig.getSchematicDirectory();}
  static void load(String n)throws Exception{c(()->{ClientSchematic.unload();ClientSchematic.load(dir().resolve(n));return 0;});for(int i=0;i<200&&ClientSchematic.get()==null;i++)w(100);w(300);}
  static void test(String id,Callable<?> t){long a=System.nanoTime();try{log("{} -> {}",id,t.call());}catch(Throwable x){Throwable y=x;while(y.getCause()!=null)y=y.getCause();log("{} -> EXCEPTION {}",id,y.toString());Schematica.LOGGER.info("QA trace",x);}log("   ({} ms)",(System.nanoTime()-a)/1000000);}
  static Schematic box(int a,int b,int d,Block fill){var s=new Schematic(a,b,d);for(var p:BlockPos.betweenClosed(0,0,0,a-1,b-1,d-1))s.setBlockState(p,fill.defaultBlockState());return s;}
  static int count(ResourceKeyLevel k,BlockPos o,int x,int y,int z,Block b){return s(()->{var l=m.getSingleplayerServer().getLevel(k.key());int n=0;for(var p:BlockPos.betweenClosed(o,o.offset(x-1,y-1,z-1)))if(l.getBlockState(p).is(b))n++;return n;});}
  record ResourceKeyLevel(net.minecraft.resources.ResourceKey<Level> key){}
  static final ResourceKeyLevel OW=new ResourceKeyLevel(Level.OVERWORLD),NE=new ResourceKeyLevel(Level.NETHER);
  static int have(Item i){return s(()->m.getSingleplayerServer().getPlayerList().getPlayers().getFirst().getInventory().countItem(i));}
  static double maxTick(){long x=0;for(long t:m.getSingleplayerServer().getTickTimesNanos())x=Math.max(x,t);return x/1e6;}
  static void run()throws Exception{}
}
