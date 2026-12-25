package com.github.lunatrius.schematica.station;
import com.github.lunatrius.schematica.schematic.*;import net.minecraft.core.*;import net.minecraft.server.level.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.state.*;import java.util.*;
public class St{
  public static StationBlockEntity at(ServerLevel l,BlockPos p){return (StationBlockEntity)l.getBlockEntity(p);}
  public static Object f(Object o,String n){try{var f=StationBlockEntity.class.getDeclaredField(n);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}
  public static String status(StationBlockEntity s){return f(s,"status").toString();}
  public static int heat(StationBlockEntity s){return (int)f(s,"heat");}
  public static int[] job(StationBlockEntity s){var j=(PrintJob)f(s,"job");return j==null?null:new int[]{j.cursor,j.order==null?-1:j.order.length,j.skipped,j.placed};}
  public static int chunks(StationBlockEntity s){return ((Set<?>)f(s,"chunks")).size();}
  public static ItemStack item(StationBlockEntity s,int i){return s.getItems().getStackInSlot(i);}
  public static void set(StationBlockEntity s,int i,ItemStack t){s.getItems().setStackInSlot(i,t);}
  public static void open(ServerPlayer p,StationBlockEntity s){p.openMenu(s,s.getBlockPos());}
  public static BlockState built(BlockState b){return StationRules.withoutExtras(PrintRules.target(b));}
  public static boolean done(BlockState want,BlockState is){return built(want)==is||StationRules.isDone(built(want),is)&&!StationRules.isBentRail(built(want),is);}
  public static Map<Item,Integer> cost(Schematic s){var m=new HashMap<Item,Integer>();for(var p:BlockPos.betweenClosed(BlockPos.ZERO,new BlockPos(s.getSize()).offset(-1,-1,-1))){var b=s.getBlockState(p);if(!b.isAir())StationRules.cost(built(b),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()).forEach((i,n)->m.merge(i,n,Integer::sum));}return m;}
  public static void heat(StationBlockEntity s,int n){try{var f=StationBlockEntity.class.getDeclaredField("heat");f.setAccessible(true);f.set(s,n);}catch(Exception e){throw new RuntimeException(e);}}
  public static String mode(StationBlockEntity s){return f(s,"mode")+" "+f(s,"protect");}
  public static void touch(ServerLevel l,BlockPos p){try{for(var x:Stations.class.getDeclaredMethods())if(x.getName().equals("networkChanged")){x.setAccessible(true);if(x.getParameterCount()==1)x.invoke(null,l);else x.invoke(null,l,p);}}catch(Exception e){throw new RuntimeException(e);}}
}
