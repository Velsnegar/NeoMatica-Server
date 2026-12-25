package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.client.gui.*;import com.github.lunatrius.schematica.schematic.*;import com.github.lunatrius.schematica.station.*;
import net.minecraft.core.*;import net.minecraft.world.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.block.state.*;import net.minecraft.world.entity.item.*;import net.minecraft.world.phys.*;import java.util.*;
public class QaNew extends QaStation{
  static void up(int l){s(()->{St.set(st(),1,l==0?ItemStack.EMPTY:new ItemStack(StationContent.UPGRADES.get(l-1).get()));return 0;});}
  static void coal(int n){s(()->{St.set(st(),0,n==0?ItemStack.EMPTY:new ItemStack(Items.COAL,n));St.heat(st(),0);return 0;});}
  static void act(String key)throws Exception{open();press(key);w(250);c(()->{m.player.closeContainer();return 0;});}
  static void mode(ReplaceMode x)throws Exception{open();press("schematica.replace."+x.name().toLowerCase());w(200);c(()->{m.player.closeContainer();return 0;});}
  static void fillWorld(Block b,int h){s(()->{for(var p:BlockPos.betweenClosed(O,O.offset(5,h-1,5)))lv().setBlock(p,b.defaultBlockState(),2);return 0;});}
  static int count(Block b){return s(()->{int n=0;for(var p:BlockPos.betweenClosed(O.offset(-1,0,-1),O.offset(7,6,7)))if(lv().getBlockState(p).is(b))n++;return n;});}
  static Block at(BlockPos p){return s(()->lv().getBlockState(p).getBlock());}
  // fuel and material in every game mode, consumption by upgrade, skipping, list
  static void one()throws Exception{setup();net();w(300);var cube=box(6,3,6,Blocks.COBBLESTONE);
    up(5);coal(0);fill(Map.of(Items.COBBLESTONE,50));hold(cube,O,"n1.nbt");print();ck("creative needs material",true,until("NO_MATERIAL",6000));ck("creative paid all",0,chest().getOrDefault(Items.COBBLESTONE,0));ck("50 built",50,count(Blocks.COBBLESTONE));
    cmd("gamemode survival");w(200);fill(Map.of(Items.COBBLESTONE,58));ck("back in survival it needs fuel",true,until("NO_FUEL",3000));ck("nothing more built",50,count(Blocks.COBBLESTONE));ck("nothing more paid",58,chest().get(Items.COBBLESTONE));
    open();shot("n_screen");c(()->{m.player.closeContainer();return 0;});cmd("gamemode creative");ck("creative ends",true,idle(6000));ck("108",108,count(Blocks.COBBLESTONE));cmd("gamemode survival");w(200);
    int[] per={20,24,30,40,50,60};for(int l=0;l<6;l++){wipe(O);up(l);coal(1);var few=box(4,1,2,Blocks.COBBLESTONE);hold(few,O,"n2.nbt");fill(Map.of(Items.COBBLESTONE,8));print();ck("level "+l+" ends",true,idle(8000));ck("heat at level "+l,1600-8*per[l],s(()->St.heat(st())));}
    // survival from the start without any fuel
    wipe(O);up(5);coal(0);hold(cube,O,"n1.nbt");fill(Map.of(Items.COBBLESTONE,108));print();ck("survival without fuel",true,until("NO_FUEL",4000));ck("not one block",0,count(Blocks.COBBLESTONE));act("schematica.station.cancel");
    // three materials, two missing: skipping goes to the end at one click
    wipe(O);coal(9);var mix=box(6,3,6,Blocks.COBBLESTONE);for(int i=0;i<6;i++){mix.setBlockState(new BlockPos(i,0,0),Blocks.GOLD_BLOCK.defaultBlockState());mix.setBlockState(new BlockPos(i,1,2),Blocks.DIRT.defaultBlockState());}hold(mix,O,"n3.nbt");fill(Map.of(Items.COBBLESTONE,96));print();ck("waits for gold",true,until("NO_MATERIAL",4000));w(1300);
    open();w(1300);ck("list",Set.of("gold_block 6 0","dirt 6 0"),c(()->{var r=new TreeSet<String>();for(var e:StationClient.getMaterials(m.player.containerMenu.containerId))if(e.needed()>e.available())r.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(e.item()).getPath()+" "+e.needed()+" "+e.available());return Set.copyOf(r);}));shot("n_list");
    press("schematica.station.skip");w(200);c(()->{m.player.closeContainer();return 0;});ck("skips to the end",true,idle(6000));ck("rest built",96,count(Blocks.COBBLESTONE));
    fill(Map.of(Items.GOLD_BLOCK,6,Items.DIRT,6));print();ck("second print fills the gaps",true,idle(6000));ck("complete",0,wrong(mix,O,true));
    log("SCROLL NEW1 "+good+" good, "+bad+" bad");}
  // replace
  static void two()throws Exception{setup();net();cmd("gamemode survival");w(300);up(5);coal(64);var cube=box(6,3,6,Blocks.COBBLESTONE);for(int i=0;i<6;i++){cube.setBlockState(new BlockPos(i,2,0),Blocks.AIR.defaultBlockState());cube.setBlockState(new BlockPos(i,2,1),Blocks.TORCH.defaultBlockState());}
    hold(cube,O,"r.nbt");
    for(var q:ReplaceMode.values()){wipe(O);if(s(()->St.job(st()))!=null)act("schematica.station.cancel");fillWorld(Blocks.IRON_BLOCK,3);setb(O.offset(1,0,1),Blocks.BEDROCK.defaultBlockState());setb(O.offset(3,1,3),Blocks.CHEST.defaultBlockState());setb(O.offset(5,2,0),Blocks.FURNACE.defaultBlockState());fill(Map.of(Items.COBBLESTONE,96,Items.TORCH,6));coal(64);mode(q);ck("mode set",q+" true",s(()->St.mode(st())));print();
      if(q==ReplaceMode.KEEP_SOLID){ck("keep: pauses",true,until("OBSTRUCTED",3000));ck("keep: iron stays",105,count(Blocks.IRON_BLOCK)+0);continue;}
      ck(q+" ends",true,idle(12000));int iron=count(Blocks.IRON_BLOCK),cob=count(Blocks.COBBLESTONE),torch=count(Blocks.TORCH);
      ck(q+" cobblestone",94,cob);ck(q+" torches",q==ReplaceMode.SOLID_WITH_SOLID?0:6,torch);ck(q+" iron left",q==ReplaceMode.SOLID_WITH_SOLID?11:q==ReplaceMode.SOLID_WITH_ANY?5:0,iron);
      ck(q+" bedrock stays",Blocks.BEDROCK,at(O.offset(1,0,1)));ck(q+" chest stays",Blocks.CHEST,at(O.offset(3,1,3)));ck(q+" furnace stays",Blocks.FURNACE,at(O.offset(5,2,0)));
      int got=chest().getOrDefault(Items.IRON_BLOCK,0)+drops(Items.IRON_BLOCK);ck(q+" iron erased",0,got);ck(q+" cobblestone left",2,chest().getOrDefault(Items.COBBLESTONE,0));}
    // not protected: chest goes with what is in it; its own chest and cables inside the area never
    wipe(O);mode(ReplaceMode.SOLID_WITH_EMPTY);act("schematica.station.protect");ck("protection off","SOLID_WITH_EMPTY false",s(()->St.mode(st())));
    setb(O.offset(1,1,1),Blocks.CHEST.defaultBlockState());s(()->{((BaseContainerBlockEntity)lv().getBlockEntity(O.offset(1,1,1))).setItem(3,new ItemStack(Items.DIAMOND,7));return 0;});setb(O.offset(3,0,3),Blocks.STONE.defaultBlockState());s(()->{lv().setBlock(O.offset(3,1,3),Blocks.OAK_DOOR.defaultBlockState(),18);lv().setBlock(O.offset(3,2,3),Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),18);return 0;});setb(O.offset(4,2,4),Blocks.WATER.defaultBlockState());
    // area that covers the station itself, its cables and barrel
    var wide=new Schematic(12,3,9);wide.setBlockState(new BlockPos(11,0,8),Blocks.COBBLESTONE.defaultBlockState());hold(wide,S.offset(-2,0,-1),"wide.nbt");fill(Map.of(Items.COBBLESTONE,3));print();ck("clears",true,idle(15000));w(300);
    ck("station, cables, barrel stay","true true true",s(()->(lv().getBlockState(S).getBlock() instanceof StationBlock)+" "+(lv().getBlockState(S.offset(2,0,0)).getBlock() instanceof CableBlock)+" "+lv().getBlockState(CH).is(Blocks.BARREL)));
    ck("diamonds, chest, door erased","0 0 0",chest().getOrDefault(Items.DIAMOND,0)+" "+chest().getOrDefault(Items.CHEST,0)+" "+chest().getOrDefault(Items.OAK_DOOR,0));ck("door and water gone","air air air",s(()->{var r="";for(int[] a:new int[][]{{3,1,3},{3,2,3},{4,2,4}})r+=(r.isEmpty()?"":" ")+(lv().getBlockState(O.offset(a[0],a[1],a[2])).isAir()?"air":"not");return r;}));ck("nothing dropped twice",0,drops(Items.DIAMOND));
    // hidden layers are not cleared
    act("schematica.station.protect");fillWorld(Blocks.IRON_BLOCK,3);var hollow=new Schematic(6,3,6);for(int x=0;x<6;x++)for(int y=0;y<3;y++)hollow.setBlockState(new BlockPos(x,y,0),Blocks.COBBLESTONE.defaultBlockState());hold(hollow,O,"hol.nbt");c(()->{var p=ClientSchematic.get();log("layer modes "+Arrays.toString(LayerMode.values()));p.setLayerMode(LayerMode.values()[1]);p.setLayer(0);return 0;});fill(Map.of(Items.COBBLESTONE,18));coal(64);print();ck("one layer ends",true,idle(9000));int left=count(Blocks.IRON_BLOCK);log("SCROLL iron left with one layer shown: "+left+" of 108");ck("other layers stay",72,left);
    // claim
    wipe(O);fillWorld(Blocks.IRON_BLOCK,3);c(()->{ClientSchematic.get().setLayerMode(LayerMode.values()[0]);return 0;});Qa.claim=true;print();ck("claim",true,until("PROTECTED",4000));ck("claim: nothing taken",108,count(Blocks.IRON_BLOCK));Qa.claim=false;
    log("SCROLL NEW2 "+good+" good, "+bad+" bad");}
  // wrench, cables, recipes, look
  static void use(BlockPos p,boolean sneak)throws Exception{s(()->{var q=sp();q.setShiftKeyDown(sneak);q.gameMode.useItemOn(q,lv(),q.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(p.getCenter(),Direction.UP,p,false));q.setShiftKeyDown(false);return 0;});w(250);}
  static void three()throws Exception{setup();net();w(300);cmd("recipe take @s *");cmd("advancement revoke @s everything");cmd("clear");cmd("gamemode survival");w(300);cmd("give @s redstone");cmd("give @s copper_ingot");cmd("give @s schematica:print_station");for(int i=1;i<5;i++)cmd("give @s schematica:speed_upgrade_"+i);w(800);
    for(String r:new String[]{"print_station","print_cable","wrench","speed_upgrade_1","speed_upgrade_2","speed_upgrade_3","speed_upgrade_4","speed_upgrade_5"})ck("book has "+r,true,s(()->sp().getRecipeBook().contains(net.minecraft.resources.ResourceLocation.parse("schematica:"+r))));
    ck("cable ends","false true true",s(()->{var a=lv().getBlockState(S.offset(2,0,0)).toString();return a.contains("=end")+" "+lv().getBlockState(S.offset(3,0,0)).toString().contains("east=end")+" "+lv().getBlockState(S.offset(1,0,0)).toString().contains("west=end");}));
    act("schematica.station.skin");w(300);ck("cables follow",true,s(()->{for(int i=1;i<4;i++)if(lv().getBlockState(S.offset(i,0,0)).getValue(StationBlock.SKIN)!=Skin.FUTURISTIC)return false;return true;}));setb(S.offset(2,0,-1),StationContent.CABLE.get().defaultBlockState());w(1300);ck("a new cable too",Skin.FUTURISTIC,s(()->lv().getBlockState(S.offset(2,0,-1)).getValue(StationBlock.SKIN)));
    cmd("gamemode creative");c(()->{m.player.getAbilities().flying=true;aim(new Vec3(60002.5,101.8,60002.6),new Vec3(60002.4,100.4,60000));return 0;});shot("n_cable_f");act("schematica.station.skin");w(300);c(()->{aim(new Vec3(60002.5,101.8,60002.6),new Vec3(60002.4,100.4,60000));return 0;});shot("n_cable_i");
    // frame
    up(1);coal(64);fill(Map.of(Items.COBBLESTONE,1700));hold(box(16,8,16,Blocks.COBBLESTONE),O,"fr.nbt");print();w(1500);c(()->{aim(new Vec3(60021,107,60025),new Vec3(60008,103,60010));return 0;});w(500);shot("n_frame_i");act("schematica.station.skin");c(()->{aim(new Vec3(59994,103,60000.5),new Vec3(60003,103,60007));return 0;});w(1200);shot("n_frame_f");
    // wrench
    for(String it:new String[]{"schematica:wrench"}){cmd("gamemode survival");cmd("item replace entity @s weapon.mainhand with "+it);w(300);use(S.offset(2,0,-1),false);ck("plain click takes nothing",true,s(()->lv().getBlockState(S.offset(2,0,-1)).getBlock() instanceof CableBlock));
      use(S.offset(2,0,-1),true);ck("cable off",Blocks.AIR,at(S.offset(2,0,-1)));ck("cable dropped",1,drops(StationContent.CABLE_ITEM.get()));use(CH,true);ck("chest is not ours",Blocks.BARREL,at(CH));
      Qa.claim=true;use(S,true);ck("claim: station stays",true,s(()->lv().getBlockState(S).getBlock() instanceof StationBlock));Qa.claim=false;cmd("gamemode adventure");w(200);use(S,true);ck("adventure: station stays",true,s(()->lv().getBlockState(S).getBlock() instanceof StationBlock));cmd("gamemode survival");w(200);
      int coal=s(()->St.item(st(),0).getCount());use(S,true);ck("station off",Blocks.AIR,at(S));ck("station, coal, upgrade dropped","1 "+coal+" 1",drops(StationContent.STATION_ITEM.get())+" "+drops(Items.COAL)+" "+drops(StationContent.UPGRADES.get(0).get()));}
    cmd("item replace entity @s weapon.mainhand with stick");w(200);ck("stick is no tool",false,c(ToolHandler::isActive));use(S.offset(1,0,0),true);ck("stick takes nothing",true,s(()->lv().getBlockState(S.offset(1,0,0)).getBlock() instanceof CableBlock));cmd("item replace entity @s weapon.mainhand with schematica:wrench");w(300);ck("wrench is the tool",true,c(ToolHandler::isActive));
    log("SCROLL NEW3 "+good+" good, "+bad+" bad");}
}
