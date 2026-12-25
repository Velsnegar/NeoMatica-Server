package com.github.lunatrius.schematica.client;
import java.lang.management.*;import java.util.*;import javax.management.*;
/** Leaves and joins the world again and again. JOIN_LOAD=1: with the large schematic, leaving while its meshes are being built. */
public class QaJoin extends QaSoak{
  static Map<String,long[]> all()throws Exception{for(int i=0;i<3;i++)System.gc();var h=(String)ManagementFactory.getPlatformMBeanServer().invoke(new ObjectName("com.sun.management:type=DiagnosticCommand"),"gcClassHistogram",new Object[]{new String[0]},new String[]{String[].class.getName()});var r=new HashMap<String,long[]>();for(var l:h.split("\n")){var p=l.trim().split("\\s+");if(p.length>3&&p[0].endsWith(":"))r.merge(p[3],new long[]{Long.parseLong(p[1]),Long.parseLong(p[2])},(a,b)->new long[]{a[0]+b[0],a[1]+b[1]});}return r;}
  static void go()throws Exception{boolean big="1".equals(System.getenv("JOIN_LOAD"));Map<String,long[]> first=null;int n=8;for(int i=0;i<n;i++){w(3000);if(big){load("Montanha.litematic");c(()->{ClientSchematic.get().setOrigin(O);return 0;});w(400);}
      c(()->{m.level.disconnect();m.disconnect(new net.minecraft.client.gui.screens.TitleScreen());return 0;});w(4000);log("PERF join {} left: heap {}MB direct {}MB native {}MB, {}",i,(int)used(),direct(),process(),objects());
      if(i==2)first=all();if(i==n-1){if(System.getenv("DUMP")!=null){java.nio.file.Files.deleteIfExists(java.nio.file.Path.of(System.getenv("DUMP")));ManagementFactory.newPlatformMXBeanProxy(ManagementFactory.getPlatformMBeanServer(),"com.sun.management:type=HotSpotDiagnostic",com.sun.management.HotSpotDiagnosticMXBean.class).dumpHeap(System.getenv("DUMP"),true);}var last=all();var f=first;last.entrySet().stream().sorted(Comparator.comparingLong(e->-(e.getValue()[1]-f.getOrDefault(e.getKey(),new long[2])[1]))).limit(28).forEach(e->log("PERF GREW {} +{} objects +{}KB",e.getKey(),e.getValue()[0]-f.getOrDefault(e.getKey(),new long[2])[0],(e.getValue()[1]-f.getOrDefault(e.getKey(),new long[2])[1])/1024));break;}
      m.execute(()->m.createWorldOpenFlows().openWorld("T",()->{}));int g=0;while((m.player==null||m.screen!=null)&&g++<600)w(100);}
    log("PERF end");}
}
