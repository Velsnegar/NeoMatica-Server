package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.create.*;import com.github.lunatrius.schematica.schematic.*;import com.github.lunatrius.schematica.station.*;
import com.simibubi.create.content.kinetics.base.*;import com.simibubi.create.content.kinetics.motor.*;
import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.resources.*;import net.minecraft.world.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.block.state.*;import net.minecraft.world.level.block.state.properties.*;import net.minecraft.world.phys.*;import java.util.*;
public class QaHitch extends QaNew{
  static final BlockPos HI=S.offset(-1,0,0),SH=S.offset(-2,0,0),MO=S.offset(-3,0,0);
  static BlockState cr(String id){return BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:"+id)).defaultBlockState();}
  static HitchBlockEntity hi(BlockPos p){return (HitchBlockEntity)lv().getBlockEntity(p);}
  static void rpm(int v)throws Exception{s(()->{((CreativeMotorBlockEntity)lv().getBlockEntity(MO)).generatedSpeed.setValue(v);return 0;});w(400);}
  static void motor(){setb(MO,cr("creative_motor").setValue(BlockStateProperties.FACING,Direction.EAST));setb(SH,cr("shaft").setValue(BlockStateProperties.AXIS,Direction.Axis.X));}
  static void hitch(BlockPos p,Direction front){setb(p,CreateSupport.HITCH.get().defaultBlockState().setValue(BlockStateProperties.FACING,front));}
  static float stress(BlockPos p){return s(()->hi(p).getOrCreateNetwork().calculateStress());}
  static void capacity(float c)throws Exception{s(()->{var mo=(KineticBlockEntity)lv().getBlockEntity(MO);mo.getOrCreateNetwork().updateCapacityFor(mo,c);return 0;});w(300);}
  static int got(){return drops(CreateSupport.HITCH_ITEM.get())+s(()->sp().getInventory().countItem(CreateSupport.HITCH_ITEM.get()));}
  static int placed(){return s(()->St.job(st())==null?-1:St.job(st())[3]);}
  static String drive()throws Exception{open();w(400);return c(()->{var r=StationClient.getStatus(m.player.containerMenu.containerId).drive().toString();m.player.closeContainer();return r;});}
  static void go1()throws Exception{setup();net();cmd("gamemode survival");w(300);up(5);coal(0);var cube=box(6,3,6,Blocks.COBBLESTONE);hold(cube,O,"h1.nbt");
    ck("no drive","NONE",drive());hitch(HI,Direction.WEST);motor();rpm(0);ck("stopped","STOPPED",drive());fill(Map.of(Items.COBBLESTONE,108));print();ck("still: no fuel",true,until("NO_FUEL",4000));ck("still: nothing",0,count(Blocks.COBBLESTONE));
    open();w(300);shot("h_stopped");c(()->{m.player.closeContainer();return 0;});
    rpm(16);w(700);ck("slow","NO_FUEL",status());ck("slow: nothing",0,count(Blocks.COBBLESTONE));
    rpm(64);ck("turning","TURNING",drive());ck("prints",true,idle(9000));ck("all there",0,wrong(cube,O,true));ck("no heat made",0,s(()->St.heat(st())));ck("chest empty",Map.of(),chest());
    wipe(O);rpm(-64);fill(Map.of(Items.COBBLESTONE,108));coal(3);print();ck("backwards",true,idle(9000));ck("coal untouched",3,s(()->St.item(st(),0).getCount()));ck("backwards all",0,wrong(cube,O,true));rpm(64);
    float[] per={4,6,8,12,16,24};for(int l=0;l<6;l++){up(l);w(1400);ck("stress "+l,per[l]*64,stress(HI));ck("speed "+l,64f,Math.abs(s(()->hi(HI).getSpeed())));}
    // without enough force
    coal(0);wipe(O);capacity(10);w(300);ck("overstressed",true,s(()->hi(HI).isOverStressed()));ck("overstressed drive","STOPPED",drive());fill(Map.of(Items.COBBLESTONE,108));print();ck("overstressed: no fuel",true,until("NO_FUEL",4000));
    coal(5);ck("coal instead",true,idle(9000));ck("coal burnt",5*1600-108*60,s(()->St.heat(st())+1600*St.item(st(),0).getCount()));
    log("SCROLL HITCH1 "+good+" good, "+bad+" bad");}
  static void go2()throws Exception{setup();net();cmd("gamemode survival");w(300);var cube=box(6,3,6,Blocks.COBBLESTONE);hitch(HI,Direction.WEST);motor();rpm(64);
    // the smaller upgrade needs less, and the network recovers
    up(5);w(1300);capacity(10);ck("too much",true,s(()->hi(HI).isOverStressed()));up(2);w(1500);ck("recovers",false,s(()->hi(HI).isOverStressed()));ck("recovers drive","TURNING",drive());
    // both looks
    c(()->{m.player.getAbilities().flying=true;aim(new Vec3(59999.0,102.2,60003.2),new Vec3(59998.8,100.4,60000));return 0;});w(300);shot("h_look_i");act("schematica.station.skin");w(400);ck("hitch follows",Skin.FUTURISTIC,s(()->lv().getBlockState(HI).getValue(StationBlock.SKIN)));ck("still turns","TURNING",drive());
    c(()->{aim(new Vec3(59999.0,102.2,60003.2),new Vec3(59998.8,100.4,60000));return 0;});w(300);shot("h_look_f");act("schematica.station.skin");open();w(500);shot("h_turning");c(()->{m.player.closeContainer();return 0;});
    // turned the wrong way, then at a cable
    hitch(HI,Direction.EAST);w(400);ck("wrong way","NONE",drive());setb(HI,Blocks.AIR.defaultBlockState());setb(SH,Blocks.AIR.defaultBlockState());setb(MO,Blocks.AIR.defaultBlockState());
    BlockPos c=S.offset(2,0,-1);hitch(c,Direction.NORTH);w(300);ck("flange",true,s(()->lv().getBlockState(S.offset(2,0,0)).toString().contains("north=end")));ck("at the cable","STOPPED",drive());hitch(c,Direction.UP);w(400);ck("no flange",true,s(()->lv().getBlockState(S.offset(2,0,0)).toString().contains("north=false")));ck("not at the cable","NONE",drive());setb(c,Blocks.AIR.defaultBlockState());
    // placing by hand: against the station, against a shaft
    cmd("gamemode creative");cmd("tp @s 59998.5 100 60002.5");cmd("item replace entity @s weapon.mainhand with schematica:rotation_hitch");w(400);
    s(()->{var q=sp();q.setShiftKeyDown(true);q.gameMode.useItemOn(q,lv(),q.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(S.getCenter().add(-.5,0,0),Direction.WEST,S,false));q.setShiftKeyDown(false);return 0;});w(300);ck("placed at the station",Direction.WEST,s(()->lv().getBlockState(HI).getValue(BlockStateProperties.FACING)));
    setb(HI,Blocks.AIR.defaultBlockState());motor();s(()->{var q=sp();q.gameMode.useItemOn(q,lv(),q.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(SH.getCenter().add(.3,0,0),Direction.EAST,SH,false));return 0;});w(300);ck("placed at the shaft",Direction.WEST,s(()->lv().getBlockState(HI).getValue(BlockStateProperties.FACING)));rpm(64);ck("placed turns","TURNING",drive());
    // both wrenches take it off, and Create's the station and a cable too
    cmd("gamemode survival");for(String it:new String[]{"schematica:wrench","create:wrench"}){hitch(HI,Direction.WEST);cmd("item replace entity @s weapon.mainhand with "+it);w(300);int n=got();use(HI,true);ck(it+" takes it off",Blocks.AIR,at(HI));ck(it+" drops it",n+1,got());ck(it+" on the ground",0,s(()->sp().getInventory().countItem(CreateSupport.HITCH_ITEM.get())));w(100);cmd("kill @e[type=item]");w(200);}
    use(S.offset(1,0,0),true);ck("Create's wrench: cable",Blocks.AIR,at(S.offset(1,0,0)));use(S,true);ck("Create's wrench: station",Blocks.AIR,at(S));ck("station dropped",1,drops(StationContent.STATION_ITEM.get()));
    // recipe, loot, tab
    ck("recipe",true,s(()->lv().getRecipeManager().byKey(ResourceLocation.parse("schematica:rotation_hitch")).isPresent()));ck("pickaxe",true,s(()->lv().getBlockState(HI).is(Blocks.AIR)&&CreateSupport.HITCH.get().defaultBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE)));
    // left without a station the load goes back; then a print for the restart
    net();up(3);hitch(HI,Direction.WEST);rpm(64);w(1500);ck("load 3",12*64f,stress(HI));setb(S,Blocks.AIR.defaultBlockState());w(6500);ck("forgets",4*64f,stress(HI));
    net();up(3);w(300);coal(0);fill(Map.of(Items.COBBLESTONE,1200));hold(box(12,8,12,Blocks.COBBLESTONE),O,"h2.nbt");print();w(2500);ck("goes",true,placed()>5);
    log("SCROLL HITCH2 "+good+" good, "+bad+" bad");}
  static void go3()throws Exception{cmd("tp @s 59998.5 100 59999.5 -40 20");w(2500);int a=placed();w(3000);int b=placed();ck("goes on after the restart",true,a>0&&b>a+20);ck("one load",12*64f,stress(HI));ck("no heat",0,s(()->St.heat(st())));ck("drive","TURNING",drive());rpm(0);w(500);ck("stops with it","NO_FUEL",status());rpm(64);w(900);ck("and goes on","PRINTING",status());log("SCROLL HITCH3 "+good+" good, "+bad+" bad "+a+" "+b);}
}
