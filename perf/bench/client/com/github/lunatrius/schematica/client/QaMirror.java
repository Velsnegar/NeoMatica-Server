package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.Schematica;import com.github.lunatrius.schematica.client.AreaSelection.Part;import com.github.lunatrius.schematica.client.printer.*;import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.schematic.*;
import net.minecraft.client.*;import net.minecraft.core.*;import net.minecraft.nbt.*;import net.minecraft.world.entity.*;import net.minecraft.world.item.*;import net.minecraft.world.level.Level;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.state.*;import net.minecraft.world.level.block.state.properties.*;import net.minecraft.world.phys.*;
import net.neoforged.bus.api.EventPriority;import net.neoforged.neoforge.client.event.InputEvent;import net.neoforged.neoforge.common.NeoForge;
import java.util.*;
public class QaMirror extends QaScroll{
  static boolean shift;
  static void put(Schematic s,int x,int y,int z,BlockState b){s.setBlockState(new BlockPos(x,y,z),b);}
  static <T extends Comparable<T>> BlockState with(Block b,Property<T> p,T v){return b.defaultBlockState().setValue(p,v);}
  static Schematic house()throws Exception{var s=new Schematic(5,5,4);
    for(int x=0;x<5;x++){for(int z=0;z<4;z++)put(s,x,0,z,Blocks.STONE.defaultBlockState());for(int y=1;y<5;y++)put(s,x,y,0,Blocks.STONE.defaultBlockState());}
    put(s,0,1,1,with(Blocks.LEVER,LeverBlock.FACE,AttachFace.FLOOR));put(s,1,1,1,Blocks.TORCH.defaultBlockState());
    var ch=with(Blocks.CHEST,ChestBlock.FACING,Direction.SOUTH);put(s,0,1,2,ch.setValue(ChestBlock.TYPE,ChestType.RIGHT));put(s,1,1,2,ch.setValue(ChestBlock.TYPE,ChestType.LEFT));
    var d=with(Blocks.OAK_DOOR,DoorBlock.FACING,Direction.SOUTH);put(s,3,1,1,d);put(s,3,2,1,d.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));put(s,3,3,1,Blocks.GOLD_BLOCK.defaultBlockState());
    put(s,4,1,3,with(Blocks.OAK_STAIRS,StairBlock.FACING,Direction.NORTH).setValue(StairBlock.SHAPE,StairsShape.OUTER_LEFT));put(s,3,1,3,with(Blocks.OAK_STAIRS,StairBlock.FACING,Direction.NORTH));put(s,4,1,2,with(Blocks.OAK_STAIRS,StairBlock.FACING,Direction.WEST));
    put(s,4,2,3,with(Blocks.OAK_TRAPDOOR,TrapDoorBlock.HALF,Half.TOP));put(s,4,2,2,Blocks.OAK_SLAB.defaultBlockState());put(s,2,1,3,with(Blocks.REPEATER,RepeaterBlock.FACING,Direction.EAST));put(s,4,1,1,with(Blocks.RAIL,RailBlock.SHAPE,RailShape.SOUTH_EAST));put(s,0,3,1,with(Blocks.WALL_TORCH,WallTorchBlock.FACING,Direction.SOUTH));put(s,2,1,2,with(Blocks.HOPPER,HopperBlock.FACING,Direction.EAST));put(s,0,1,3,with(Blocks.PISTON,BlockStateProperties.FACING,Direction.UP));put(s,1,1,3,with(Blocks.OAK_LOG,RotatedPillarBlock.AXIS,Direction.Axis.X));
    s.setBlockEntity(new BlockPos(1,1,2),TagParser.parseTag("{id:\"minecraft:chest\",x:1,y:1,z:2,Items:[{Slot:3b,id:\"minecraft:diamond\",count:7}]}"));
    s.addEntity(TagParser.parseTag("{id:\"minecraft:painting\",variant:\"minecraft:match\",facing:0b,TileX:1,TileY:2,TileZ:1,Pos:[2.0d,3.0d,1.03125d],Rotation:[0f,0f]}"));
    s.addEntity(TagParser.parseTag("{id:\"minecraft:item_frame\",Facing:3b,TileX:4,TileY:3,TileZ:1,Pos:[4.5d,3.5d,1.03125d],Rotation:[0f,0f],Item:{id:\"minecraft:clock\",count:1}}"));
    s.addEntity(TagParser.parseTag("{id:\"minecraft:armor_stand\",Pos:[2.5d,1.0d,1.6d],Rotation:[0f,0f],NoGravity:1b}"));return s;}
  static String diff(Schematic a,Schematic b){if(!a.getSize().equals(b.getSize()))return "size "+a.getSize()+" "+b.getSize();for(var p:BlockPos.betweenClosed(BlockPos.ZERO,new BlockPos(a.getSize()).offset(-1,-1,-1)))if(a.getBlockState(p)!=b.getBlockState(p))return p.toShortString()+" "+a.getBlockState(p)+" / "+b.getBlockState(p);if(!a.getBlockEntities().keySet().equals(b.getBlockEntities().keySet()))return "block entities";return a.getEntities().equals(b.getEntities())?"":"entities "+a.getEntities()+" / "+b.getEntities();}
  static Schematic remade(Placement p)throws Exception{var o=p.getSchematic();var f=Placement.class.getDeclaredMethod("remake",boolean.class,java.util.function.Consumer.class);f.setAccessible(true);var g=Placement.class.getDeclaredMethod("change",java.util.function.Supplier.class);g.setAccessible(true);boolean over=(boolean)Qa.f(Placement.class,"upsideDown",p);g.invoke(p,(java.util.function.Supplier<Object>)(()->{try{return f.invoke(p,over,(java.util.function.Consumer<Object>)x->{});}catch(Exception e){throw new RuntimeException(e);}}));for(int i=0;i<600&&QaPerf.chg();i++)Thread.sleep(50);return p.getSchematic();}
  static void mirrorAt(Direction f,boolean in,int way)throws Exception{var b=holo();var at=mid(b,f);aim(in?b.getCenter():at.add(st(f,4)),at);shift=true;wheel(way);shift=false;}
  static void suite(boolean dedicated)throws Exception{
    NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,(InputEvent.MouseScrollingEvent e)->{if(shift&&ToolHandler.isActive()&&ToolHandler.scroll(e.getScrollDeltaY(),false,false,true))e.setCanceled(true);});
    cmd("gamemode creative");cmd("effect give @s levitation 1 0");c(()->{m.player.getAbilities().flying=true;m.player.onUpdateAbilities();return 0;});cmd("tp @s 50000 100 50000");w(3500);cmd("clear");cmd("gamemode creative");cmd("clear");cmd("give @s schematica:wrench");w(500);
    java.nio.file.Files.createDirectories(ClientConfig.getSchematicDirectory());var file=ClientConfig.getSchematicDirectory().resolve("house.nbt");
    c(()->{m.options.mouseWheelSensitivity().set(1D);SchematicWriter.write(house(),file);ClientSchematic.unload();ClientSchematic.load(file);return 0;});for(int i=0;i<100&&ClientSchematic.get()==null;i++)w(100);
    c(()->{for(int i=0;i<9;i++)if(m.player.getInventory().getItem(i).is(Items.STICK))m.player.getInventory().selected=i;var pl=ClientSchematic.get();AreaSelection.clear();mode(ToolHandler.Mode.MOVE_SCHEMATIC);var home=m.player.position();pl.setOrigin(new BlockPos(50020,130,50020));int slot=m.player.getInventory().selected;
      for(int turn=0;turn<4;turn++){for(var f:Direction.values())for(boolean in:new boolean[]{false,true})for(int way:new int[]{1,-1}){String n="turn "+turn+" "+f+" in "+in+" way "+way;var before=pl.getSchematic();var box=holo();mirrorAt(f,in,way);
          check(n+" box",box,holo());check(n+" content","",diff(SchematicTransform.mirror(before,f.getAxis()),pl.getSchematic()));check(n+" slot",slot,m.player.getInventory().selected);mirrorAt(f,in,-way);check(n+" twice","",diff(before,pl.getSchematic()));}
        pl.rotate();}
      var rnd=new Random(5);for(int i=0;i<60;i++){if(rnd.nextInt(3)==0)pl.rotate();else mirrorAt(Direction.values()[rnd.nextInt(6)],rnd.nextBoolean(),1);var now=pl.getSchematic();check("chain "+i,"",diff(remade(pl),now));}
      // nothing to mirror: the slot turns
      for(String t:new String[]{"no target","hidden","no shift","selection in front"}){var b=holo();var s=pl.getSchematic();var at=mid(b,Direction.UP);aim(at.add(0,9,0),t.equals("no target")?at.add(0,50,0):at);if(t.equals("hidden"))pl.toggleVisible();if(t.equals("selection in front")){mode(ToolHandler.Mode.SELECT_AREA);var q=BlockPos.containing(at).above(3);AreaSelection.setCorner(Part.CORNER_1,q.offset(-3,0,-3));AreaSelection.setCorner(Part.CORNER_2,q.offset(3,1,3));}
        shift=!t.equals("no shift");wheel(1);shift=false;check(t+" same","",diff(s,pl.getSchematic()));check(t+" slot",Math.floorMod(slot-1,9),m.player.getInventory().selected);m.player.getInventory().selected=slot;if(!pl.isVisible())pl.toggleVisible();mode(ToolHandler.Mode.MOVE_SCHEMATIC);AreaSelection.clear();}
      m.player.setPos(home);m.player.setDeltaMovement(Vec3.ZERO);ClientSchematic.unload();ClientSchematic.load(file);return 0;});
    for(int i=0;i<100&&ClientSchematic.get()==null;i++)w(100);w(500);
    // print every combination and compare the world with the hologram
    int[] combos=dedicated?new int[0]:new int[]{0,1,2,3,4,5,6,7};int number=0;
    for(int combo:combos){int k=combo,z0=50030+20*number;int turns=number++;
      cmd("tp @s 50002.5 110 "+(z0+2)+" 0 60");w(1800);cmd("kill @e[type=!player,distance=..30]");cmd("time set noon");cmd("weather clear");cmd("fill 49998 99 "+(z0-3)+" 50010 112 "+(z0+8)+" air");w(300);
      c(()->{ClientSchematic.unload();ClientSchematic.load(file);return 0;});for(int i=0;i<100&&ClientSchematic.get()==null;i++)w(50);
      c(()->{var pl=ClientSchematic.get();m.player.getAbilities().flying=true;pl.setOrigin(new BlockPos(50000,103,z0));mode(ToolHandler.Mode.MOVE_SCHEMATIC);
        if((k&1)!=0)mirrorAt(Direction.EAST,false,1);if((k&2)!=0)mirrorAt(Direction.UP,false,1);if((k&4)!=0)mirrorAt(Direction.SOUTH,false,1);for(int i=0;i<turns%4;i++)pl.rotate();return 0;});
      cmd("tp @s 50002.5 109.2 "+(z0+2)+" 0 60");w(700);if(dedicated){cmd("fill 49999 102 "+(z0-2)+" 50006 102 "+(z0+6)+" glass");}
      if(k==0||k==2){cmd("tp @s 50002.5 104 "+(z0+(k==2?-4:8))+(k==2?" 0 5":" 180 5"));w(900);shot("mirror"+k+"a");cmd("tp @s 50002.5 109.2 "+(z0+2)+" 0 60");w(500);};c(()->{m.setScreen(null);m.player.getAbilities().flying=true;com.github.lunatrius.schematica.client.printer.CreativePaste.start(ClientSchematic.get());return 0;});
      if(dedicated){double[][] around={{2.5,109,2.5},{-1.5,104,2},{2.5,104,-1.7},{6.5,104,2},{2.5,104,6.5},{-1,107,-1},{6,107,6}};for(double[] q:around){cmd("tp @s "+(50000+q[0])+" "+q[1]+" "+(z0+q[2]));w(1700);}}else w(1500);
      c(()->{return 0;});w(400);if(k==0||k==2){cmd("tp @s 50002.5 104 "+(z0+(k==2?-4:8))+(k==2?" 0 5":" 180 5"));w(400);shot("mirror"+k+"b");}
      var pl=c(ClientSchematic::get);var s=pl.getSchematic();var o=pl.getOrigin();
      String wrong=c(()->{var t=new StringBuilder();int n=0,good=0;for(var p:BlockPos.betweenClosed(BlockPos.ZERO,new BlockPos(s.getSize()).offset(-1,-1,-1))){var want=s.getBlockState(p);var got=m.level.getBlockState(p.offset(o));if(want.isAir()&&got.isAir())continue;n++;boolean okay=dedicated?BlockComparison.matches(want,got):want==got;if(okay)good++;else t.append(p.toShortString()+" want "+want+" got "+got+"; ");}log("combination "+k+" turns "+turns%4+": "+good+" of "+n+" blocks as in the hologram");return t.toString();});
      if(dedicated)log("not printed by clicks: "+wrong);else check("print "+k,"",wrong);
      if(!dedicated){var sv=m.getSingleplayerServer();String e=sv.submit(()->{var t="";var lv=sv.overworld();for(var tag:s.getEntities()){var q=tag.getList("Pos",6);var want=new Vec3(q.getDouble(0)+o.getX(),q.getDouble(1)+o.getY(),q.getDouble(2)+o.getZ());var type=EntityType.by(tag).get();var near=lv.getEntities((Entity)null,AABB.ofSize(want,3,3,3),x->x.getType()==type);if(near.size()!=1||near.get(0).position().distanceTo(want)>0.05)t+=tag.getString("id")+" want "+want+" got "+near.stream().map(x->x.position().toString()).toList()+"; ";else if(near.get(0) instanceof net.minecraft.world.entity.decoration.HangingEntity h&&!h.survives())t+=tag.getString("id")+" would fall; ";}
          for(var p:s.getBlockEntities().keySet())if(!(lv.getBlockEntity(p.offset(o)) instanceof net.minecraft.world.Container ct&&ct.getItem(3).getCount()==7&&ct.getItem(3).is(Items.DIAMOND)))t+="chest lost its items; ";return t;}).join();check("entities and items "+k,"",e);}}
    log("MIRROR dedicated "+dedicated+": "+ok+" checks passed, "+bad+" failed");}
}
