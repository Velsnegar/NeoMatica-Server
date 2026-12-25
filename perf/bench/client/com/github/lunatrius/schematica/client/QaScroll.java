package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.Schematica;import com.github.lunatrius.schematica.client.AreaSelection.Part;import com.github.lunatrius.schematica.client.gui.*;import com.github.lunatrius.schematica.client.printer.*;import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.schematic.*;
import net.minecraft.client.*;import net.minecraft.core.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.phys.*;
import net.neoforged.bus.api.EventPriority;import net.neoforged.neoforge.client.event.InputEvent;import net.neoforged.neoforge.common.NeoForge;
import java.nio.file.*;import java.util.*;import java.util.concurrent.*;
public class QaScroll{
  static final Minecraft m=Minecraft.getInstance();static int ok,bad,events;static boolean alt;
  static <T> T c(Callable<T> x){return m.submit(()->{try{return x.call();}catch(Exception e){throw new CompletionException(e);}}).join();}
  static void w(int ms)throws Exception{Thread.sleep(ms);}
  static void cmd(String x)throws Exception{c(()->{m.player.connection.sendCommand(x);return 0;});w(250);}
  static void log(String s){Schematica.LOGGER.info("QA SCROLL "+s);}
  static void check(String n,Object want,Object got){if(want.equals(got))ok++;else{bad++;log("WRONG "+n+": expected "+want+" got "+got);}}
  static void mode(ToolHandler.Mode x)throws Exception{var f=ToolHandler.class.getDeclaredField("mode");f.setAccessible(true);f.set(null,x);}
  static void wheel(double y)throws Exception{var x=MouseHandler.class.getDeclaredMethod("onScroll",long.class,double.class,double.class);x.setAccessible(true);x.invoke(m.mouseHandler,m.getWindow().getWindow(),0D,y);}
  static void aim(Vec3 eye,Vec3 at){var p=m.player;p.setPos(eye.x,eye.y-p.getEyeHeight(),eye.z);var d=at.subtract(eye);p.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));p.setXRot((float)Math.toDegrees(-Math.atan2(d.y,Math.sqrt(d.x*d.x+d.z*d.z))));p.yRotO=p.getYRot();p.xRotO=p.getXRot();}
  static Vec3 st(Direction f,double a){return new Vec3(f.getStepX(),f.getStepY(),f.getStepZ()).scale(a);}
  static Vec3 mid(AABB b,Direction f){return b.getCenter().add(new Vec3(b.getXsize()/2,b.getYsize()/2,b.getZsize()/2).multiply(f.getStepX(),f.getStepY(),f.getStepZ()));}
  static AABB area(){return AABB.of(AreaSelection.getBox());}
  static AABB holo(){return ClientSchematic.get().getBounds();}
  static AABB moved(AABB b,Direction d,int n){return b.move(st(d,n));}
  static AABB resized(AABB b,Direction f,int n){double s=f.getAxis()==Direction.Axis.X?b.getXsize():f.getAxis()==Direction.Axis.Y?b.getYsize():b.getZsize();if(s+n<1)return b;boolean pos=f.getAxisDirection()==Direction.AxisDirection.POSITIVE;var d=st(f,n);return pos?new AABB(b.minX,b.minY,b.minZ,b.maxX+d.x,b.maxY+d.y,b.maxZ+d.z):new AABB(b.minX+d.x,b.minY+d.y,b.minZ+d.z,b.maxX,b.maxY,b.maxZ);}
  static void six(String n,Callable<AABB> box,Callable<AABB> other)throws Exception{for(var f:Direction.values())for(int way:new int[]{1,-1})for(double dist:new double[]{0.5,4,120,-1}){var b=box.call();var o=other==null?null:other.call();
      var side=f.getAxis().isVertical()?new Vec3(dist*0.7,0,dist*0.6):new Vec3(f.getStepX()==0?dist*0.8:0,dist*0.7,f.getStepZ()==0?dist*0.8:0);
      for(int diag=0;diag<2;diag++){b=box.call();boolean in=dist<0;var at=mid(b,f);aim(in?b.getCenter():at.add(st(f,dist)).add(diag==0?Vec3.ZERO:side),at);int slot=m.player.getInventory().selected;alt=true;wheel(way);alt=false;
        check(n+" "+f+" way "+way+" dist "+dist+" diag "+diag,n.contains("area")||n.contains("clicked")?resized(b,f,in?way:-way):moved(b,in?f:f.getOpposite(),way),box.call());check(n+" hotbar",slot,m.player.getInventory().selected);if(o!=null)check(n+" other stays",o,other.call());if(in)break;}}}
  static final BlockPos BASE=new BlockPos(40020,100,40000);
  static void call(String n)throws Exception{var x=ToolHandler.class.getDeclaredMethod(n);x.setAccessible(true);x.invoke(null);}
  static void shot(String n)throws Exception{w(700);c(()->{net.minecraft.client.Screenshot.grab(m.gameDirectory,n+".png",m.getMainRenderTarget(),t->{});return 0;});w(500);}
  static void jump(String n,BlockPos p,boolean want)throws Exception{cmd("tp @s 40000.5 100 40000.5 0 0");w(700);c(()->{m.setScreen(new ChestsScreen());return 0;});w(300);var from=c(()->m.player.position());c(()->{Supplies.teleport(p);m.setScreen(null);return 0;});w(1500);var to=c(()->m.player.position());boolean near=to.distanceTo(p.getCenter())<2.6;check(n+" "+p+" from "+from+" to "+to,want,near);if(want)check(n+" free",true,c(()->m.level.noCollision(m.player)));if(want){var look=c(()->m.player.getViewVector(1));check(n+" looks at it",true,look.dot(p.getCenter().subtract(c(()->m.player.getEyePosition())).normalize())>0.95);}}
  static void suite(boolean dedicated)throws Exception{
    // the Alt key itself cannot be pressed from here; everything after it is the real code
    NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,(InputEvent.MouseScrollingEvent e)->{events++;if(alt&&ToolHandler.isActive()&&ToolHandler.scroll(e.getScrollDeltaY(),false,true,false))e.setCanceled(true);});
    cmd("gamemode creative");cmd("effect give @s levitation 1 0");c(()->{m.player.getAbilities().flying=true;m.player.onUpdateAbilities();return 0;});cmd("tp @s 40000 100 40000");w(3500);cmd("fill 40019 100 39999 40026 100 40006 stone");cmd("setblock 40025 103 40005 stone");cmd("tp @s 40000 100 40000");w(600);cmd("clear");cmd("give @s schematica:wrench");w(500);
    Files.createDirectories(ClientConfig.getSchematicDirectory());
    c(()->{m.player.getAbilities().flying=true;var s=new Schematic(3,2,5);for(var p:BlockPos.betweenClosed(0,0,0,2,1,4))s.setBlockState(p,Blocks.STONE.defaultBlockState());s.setBlockState(BlockPos.ZERO,Blocks.GOLD_BLOCK.defaultBlockState());SchematicWriter.write(s,ClientConfig.getSchematicDirectory().resolve("scroll.nbt"));m.options.mouseWheelSensitivity().set(1D);
      ClientSchematic.unload();ClientSchematic.load(ClientConfig.getSchematicDirectory().resolve("scroll.nbt"));return 0;});for(int i=0;i<100&&ClientSchematic.get()==null;i++)w(100);
    log("tool in hand "+ToolHandler.isActive());
    c(()->{for(int i=0;i<9;i++)if(m.player.getInventory().getItem(i).is(Items.STICK))m.player.getInventory().selected=i;
      var pl=ClientSchematic.get();var home=m.player.position();pl.setOrigin(new BlockPos(40010,140,40010));
      mode(ToolHandler.Mode.MOVE_SCHEMATIC);AreaSelection.clear();
      six("hologram",QaScroll::holo,null);pl.rotate();check("turned size",5.0,holo().getXsize());six("turned",QaScroll::holo,null);pl.mirror(m.player);six("mirrored",QaScroll::holo,null);
      mode(ToolHandler.Mode.SELECT_AREA);
      for(int[] z:new int[][]{{0,0,0},{6,3,9},{299,150,299}}){AreaSelection.setCorner(Part.CORNER_1,new BlockPos(41000,0,41000));AreaSelection.setCorner(Part.CORNER_2,new BlockPos(41000+z[0],z[1],41000+z[2]));AreaSelection.select(Part.WHOLE);six("area "+z[0],QaScroll::area,QaScroll::holo);}
      // marked with real clicks on the ground, then the wheel at once: the case that failed
      AreaSelection.clear();for(int turn=0;turn<2;turn++){int j=0;for(var g:new BlockPos[]{BASE,BASE.offset(5,3,5)}){aim(Vec3.atCenterOf(g).add(0,4,0.3),Vec3.atCenterOf(g));if(j++==turn%2)call("primary");else call("secondary");}check("clicked whole",Part.WHOLE,AreaSelection.getSelected());check("clicked box",6.0,area().getXsize());six("clicked "+turn,QaScroll::area,QaScroll::holo);}
      AreaSelection.clear();aim(Vec3.atCenterOf(BASE).add(0,4,0.3),Vec3.atCenterOf(BASE));call("secondary");alt=true;wheel(1);alt=false;check("one point only",BASE.below(),AreaSelection.getCorner(Part.CORNER_2));
      // both in line: the hologram is nearer, then the area
      var b=holo();AreaSelection.setCorner(Part.CORNER_1,BlockPos.containing(b.minX,b.minY,b.minZ-6));AreaSelection.setCorner(Part.CORNER_2,BlockPos.containing(b.maxX-1,b.maxY-1,b.minZ-4));
      var at=mid(b,Direction.SOUTH);aim(at.add(0,0,5),at);var a=area();alt=true;wheel(1);check("nearest hologram",moved(b,Direction.NORTH,1),holo());check("area stays",a,area());
      b=holo();var an=mid(a,Direction.NORTH);aim(an.add(0,0,-5),an);wheel(1);check("nearest area",resized(a,Direction.NORTH,-1),area());check("hologram stays",b,holo());
      // a chosen corner keeps moving alone
      a=area();var c1=AreaSelection.getCorner(Part.CORNER_1);var c2=AreaSelection.getCorner(Part.CORNER_2);AreaSelection.select(Part.CORNER_1);var top=mid(new AABB(c1),Direction.UP);aim(top.add(0,3,0),top);wheel(1);check("corner",c1.below(),AreaSelection.getCorner(Part.CORNER_1));check("other corner",c2,AreaSelection.getCorner(Part.CORNER_2));AreaSelection.select(Part.WHOLE);
      // move mode ignores the invisible area
      mode(ToolHandler.Mode.MOVE_SCHEMATIC);a=area();b=holo();an=mid(a,Direction.NORTH);aim(an.add(0,0,-5),an);wheel(1);check("area unseen",a,area());check("through it to the hologram",moved(b,Direction.SOUTH,1),holo());
      // nothing to move: the hotbar turns
      Runnable none=()->{};for(String t:new String[]{"no target","hidden","no alt","no stick","gui"}){a=area();b=holo();at=mid(b,Direction.UP);aim(at.add(0,5,0),t.equals("no target")?at.add(0,50,0):at);if(t.equals("hidden"))pl.toggleVisible();alt=!t.equals("no alt");int slot=m.player.getInventory().selected;if(t.equals("no stick"))m.player.getInventory().selected=slot=(slot+4)%9;int ev=events;if(t.equals("gui"))m.setScreen(new ControlScreen());wheel(1);
        check(t+" hologram",b,holo());check(t+" area",a,area());check(t+" hotbar",t.equals("gui")?slot:Math.floorMod(slot-1,9),m.player.getInventory().selected);check(t+" event",t.equals("gui")?0:1,events-ev);if(t.equals("gui"))m.setScreen(null);
        for(int i=0;i<9;i++)if(m.player.getInventory().getItem(i).is(Items.STICK))m.player.getInventory().selected=i;if(!pl.isVisible())pl.toggleVisible();mode(ToolHandler.Mode.MOVE_SCHEMATIC);}
      alt=false;b=holo();at=mid(b,Direction.UP);
      // put it near and move it for the print
      pl.setOrigin(BlockPos.containing(home).offset(-2,-4,2));for(var f:new Direction[]{Direction.NORTH,Direction.UP,Direction.WEST}){at=mid(holo(),f);aim(at.add(st(f,3)),at);b=holo();alt=true;wheel(1);alt=false;check("before print "+f,moved(b,f.getOpposite(),1),holo());}
      m.player.setPos(home);m.player.setDeltaMovement(Vec3.ZERO);return 0;});
    if(dedicated){log("dedicated true: "+ok+" checks passed, "+bad+" failed");return;}
    var o=c(()->ClientSchematic.get().getOrigin());var sc=c(()->ClientSchematic.get().getSchematic());cmd("fill "+(o.getX()-2)+" "+(o.getY()-1)+" "+(o.getZ()-2)+" "+(o.getX()+7)+" "+(o.getY()-1)+" "+(o.getZ()+7)+" glass");
    c(()->{m.player.setPos(o.getX()+sc.getWidth()/2.0,o.getY()+2.2,o.getZ()+sc.getLength()/2.0);m.player.getAbilities().flying=true;com.github.lunatrius.schematica.client.printer.CreativePaste.start(ClientSchematic.get());return 0;});w(6000);
    int n=c(()->{int k=0;for(var p:BlockPos.betweenClosed(BlockPos.ZERO,new BlockPos(sc.getSize()).offset(-1,-1,-1)))if(m.level.getBlockState(p.offset(o))==sc.getBlockState(p))k++;return k;});check("printed at the moved place",30,n);c(()->{return 0;});
    log("dedicated "+dedicated+": "+ok+" checks passed, "+bad+" failed");}
}
