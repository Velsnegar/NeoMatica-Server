package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.schematic.*;import com.github.lunatrius.schematica.station.*;import net.minecraft.core.*;import net.minecraft.nbt.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.block.state.*;import net.minecraft.world.level.block.state.properties.*;import net.neoforged.neoforge.network.PacketDistributor;import java.util.*;
public class QaAttack extends QaStation{
  static void put1(Schematic x,BlockState b){x.setBlockState(BlockPos.ZERO,b);}
  static Schematic one(BlockState b){var x=new Schematic(1,1,1);put1(x,b);return x;}
  static int id(){return c(()->m.player.containerMenu.containerId);}
  static void send(int id,BlockPos at,byte[] b,int claimed)throws Exception{c(()->{PacketDistributor.sendToServer(new StationNetwork.UploadStart(id,at,"x",claimed));for(int i=0;i<b.length;i+=30000)PacketDistributor.sendToServer(new StationNetwork.UploadPart(Arrays.copyOfRange(b,i,Math.min(b.length,i+30000))));return 0;});}
  static void close()throws Exception{c(()->{m.player.closeContainer();return 0;});w(150);}
  static void stop()throws Exception{open();if(s(()->St.job(st()))!=null)press("schematica.station.cancel");w(200);close();}
  static BlockState at(BlockPos p){return s(()->lv().getBlockState(p));}
  static void coal(){s(()->{St.set(st(),0,new ItemStack(Items.COAL,64));St.set(st(),1,new ItemStack(StationContent.UPGRADES.get(4).get()));return 0;});}
  static void part1()throws Exception{setup();net();coal();cmd("gamemode survival");
    for(String x:s(()->Atk.drops(lv())))log("SCROLL DROPS "+x);
    var h=Atk.encode(house());log("SCROLL FUZZ "+Atk.fuzz(h));
    var stone=Atk.encode(box(3,3,3,Blocks.STONE));fill(Map.of(Items.STONE,64));
    // forged packets
    open();int i=id();send(i+5,O,stone,stone.length);w(400);ck("wrong menu",true,s(()->St.job(st()))==null);
    c(()->{PacketDistributor.sendToServer(new StationNetwork.UploadPart(stone));return 0;});w(300);ck("part without start",true,s(()->St.job(st()))==null);
    for(int n:new int[]{-1,0,Integer.MAX_VALUE,Integer.MIN_VALUE,stone.length-1}){send(i,O,stone,n);w(300);ck("claimed length "+n,true,s(()->St.job(st()))==null);}
    for(var p:new BlockPos[]{new BlockPos(33554431,100,33554431),new BlockPos(-33554432,-2048,-33554432),new BlockPos(29999999,2047,0),S.offset(600,0,0)}){send(i,p,stone,stone.length);w(400);ck("origin "+p.toShortString(),true,s(()->St.job(st()))==null);}
    close();send(i,O,stone,stone.length);w(400);ck("closed menu",true,s(()->St.job(st()))==null);
    // height out of the world: skipped, never paid
    open();send(id(),S.offset(0,2000,0),stone,stone.length);w(1200);ck("above the world",64,chest().get(Items.STONE));close();
    // protected bent rail
    setb(O.below(),Blocks.STONE.defaultBlockState());setb(O,Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE,RailShape.EAST_WEST));hold(one(Blocks.RAIL.defaultBlockState()),O,"rail.nbt");Qa.claim=true;print();w(700);log("SCROLL PROTECTED RAIL is now "+at(O));Qa.claim=false;if(s(()->St.job(st()))!=null)stop();wipe(O);
    // waterlogged is free
    fill(Map.of(Items.STONE_SLAB,1,Items.WATER_BUCKET,1));hold(one(Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true)),O,"slab.nbt");print();w(900);log("SCROLL WATERLOGGED "+at(O)+" chest "+chest());wipe(O);
    // command block by a creative player without permission
    var sv=m.getSingleplayerServer();s(()->{var data=sv.getWorldData();var fs=data.getClass().getDeclaredField("settings");fs.setAccessible(true);var old=(net.minecraft.world.level.LevelSettings)fs.get(data);sv.getPlayerList().getPlayers().get(0).setGameMode(net.minecraft.world.level.GameType.CREATIVE);fs.set(data,new net.minecraft.world.level.LevelSettings(old.levelName(),old.gameType(),old.hardcore(),old.difficulty(),false,old.gameRules(),old.getDataConfiguration()));return 0;});w(300);
    log("SCROLL may use command blocks: "+s(()->sp().canUseGameMasterBlocks()));hold(one(Blocks.COMMAND_BLOCK.defaultBlockState()),O,"cb.nbt");s(()->{St.open(sp(),st());return 0;});w(400);press("schematica.gui.startprint");w(900);log("SCROLL COMMAND BLOCK placed: "+at(O));
    s(()->{var data=sv.getWorldData();var fs=data.getClass().getDeclaredField("settings");fs.setAccessible(true);var old=(net.minecraft.world.level.LevelSettings)fs.get(data);fs.set(data,new net.minecraft.world.level.LevelSettings(old.levelName(),old.gameType(),old.hardcore(),old.difficulty(),true,old.gameRules(),old.getDataConfiguration()));return 0;});
    log("SCROLL ATTACK1 "+good+" good, "+bad+" bad");}
  static long used(){System.gc();var r=Runtime.getRuntime();return (r.totalMemory()-r.freeMemory())>>20;}
  static void part2()throws Exception{setup();net();coal();cmd("gamemode survival");
    // flood of uploads
    var big=Atk.encode(box(400,100,400,Blocks.STONE));log("SCROLL one upload is "+big.length+" bytes, heap max "+(Runtime.getRuntime().maxMemory()>>20));open();int i=id();long before=used();long[] peak={0};int[] busy={0};boolean[] on={true};var watch=new Thread(()->{while(on[0]){var r=Runtime.getRuntime();peak[0]=Math.max(peak[0],(r.totalMemory()-r.freeMemory())>>20);busy[0]=Math.max(busy[0],(int)Thread.getAllStackTraces().values().stream().filter(t->Arrays.stream(t).anyMatch(e->e.getClassName().endsWith("PrintOrder")||e.getClassName().endsWith("PrintData"))).count());try{Thread.sleep(40);}catch(Exception e){}}});watch.setDaemon(true);watch.start();
    long t=System.currentTimeMillis();for(int k=0;k<12;k++)send(i,O,big,big.length);w(6000);on[0]=false;log("SCROLL FLOOD 12 uploads: threads working at once "+busy[0]+", memory "+before+" -> peak "+peak[0]+" MB, worst tick "+Qa.maxTick()+" ms");w(200);press("schematica.station.cancel");w(300);close();
    // corrupt and missing file
    fill(Map.of(Items.COBBLESTONE,300));for(int k=0;k<2;k++){final int kk=k;hold(box(8,4,8,Blocks.COBBLESTONE),O,"f.nbt");wipe(O);print();w(600);s(()->{Atk.corrupt(st(),m.getSingleplayerServer(),kk==0?new byte[]{1,2,3}:null);return 0;});w(700);ck("lost file "+k,true,s(()->St.job(st()))==null&&status().equals("IDLE"));}
    // chests
    wipe(O);for(int k=0;k<60;k++){var p=S.offset(-1-k%2,0,-2-k);setb(S.offset(-1,0,-2-k),StationContent.CABLE.get().defaultBlockState());setb(S.offset(-2,0,-2-k),Blocks.BARREL.defaultBlockState());setb(S.offset(0,0,-2-k),Blocks.BARREL.defaultBlockState());}setb(S.offset(0,0,-1),StationContent.CABLE.get().defaultBlockState());setb(S.offset(-1,0,-1),StationContent.CABLE.get().defaultBlockState());
    for(int filled=0;filled<2;filled++){final int f=filled;s(()->{for(int k=0;k<60;k++)for(int x:new int[]{-2,0})if(lv().getBlockEntity(S.offset(x,0,-2-k)) instanceof BaseContainerBlockEntity c)for(int q=0;q<27;q++)c.setItem(q,f==0?ItemStack.EMPTY:new ItemStack(Items.DIRT,64));return 0;});
      fill(Map.of(Items.COBBLESTONE,1500));wipe(O);hold(box(8,16,8,Blocks.COBBLESTONE),O,"g.nbt");coal();w(4500);double idle=avg();print();w(5000);log("SCROLL CHESTS "+(filled==0?"empty":"full")+": chests "+s(()->st().getChests().size())+", tick at rest "+idle+" ms, printing "+avg()+" ms, placed "+Arrays.toString(s(()->St.job(st()))));stop();}
    log("SCROLL ATTACK2 "+good+" good, "+bad+" bad");}
  static double avg(){return s(()->{long x=0;int n=0;for(long t:m.getSingleplayerServer().getTickTimesNanos()){x+=t;n++;}return Math.round(x/n/10000.0)/100.0;});}
  static final Schematic CR=null;static Schematic floor(){return box(60,2,32,Blocks.COBBLESTONE);}static final BlockPos FO=S.offset(-20,0,3);
  static void crash()throws Exception{setup();cmd("fill 59975 100 60003 60045 102 60064 air");net();coal();s(()->{for(int x=1;x<4;x++){lv().setBlock(CH.offset(x,0,0),Blocks.AIR.defaultBlockState(),3);}lv().setBlock(CH,StationContent.CABLE.get().defaultBlockState(),3);for(int k=0;k<5;k++){var p=CH.offset(k<3?0:1,k==0?1:k==1?-0:0,k==2?-1:0);}return 0;});
    setb(CH.above(),Blocks.BARREL.defaultBlockState());setb(CH.north(),Blocks.BARREL.defaultBlockState());setb(CH.east(),Blocks.BARREL.defaultBlockState());setb(CH.south(),Blocks.BARREL.defaultBlockState());s(()->{for(var p:new BlockPos[]{CH.above(),CH.north(),CH.east(),CH.south()})for(int q=0;q<27;q++)((BaseContainerBlockEntity)lv().getBlockEntity(p)).setItem(q,new ItemStack(Items.COBBLESTONE,64));return 0;});
    hold(floor(),FO,"floor.nbt");cmd("gamemode survival");w(12000);print();w(27000);log("SCROLL CRASH at "+Arrays.toString(s(()->St.job(st())))+" "+status());Runtime.getRuntime().halt(1);}
  static void after()throws Exception{cmd("tp  59998.5 100 59999.5 -40 20");w(100);s(()->{return 0;});int[] j=s(()->St.job(st()));log("SCROLL AFTER the crash "+Arrays.toString(j));for(int i=0;i<900&&s(()->St.job(st())!=null&&!St.status(st()).equals("NO_FUEL")&&!St.status(st()).equals("NO_MATERIAL"));i++)w(50);
    int left=s(()->{int n=0;for(var p:new BlockPos[]{CH.above(),CH.north(),CH.east(),CH.south()})n+=((BaseContainerBlockEntity)lv().getBlockEntity(p)).countItem(Items.COBBLESTONE);return n;});int miss=wrong(floor(),FO,true);log("SCROLL AFTER end "+status()+" "+Arrays.toString(s(()->St.job(st())))+": missing in the building "+miss+", stone left "+left+", built+left-6912 = "+(3840-miss+left-6912));}
  static CompoundTag sign(String line){var f=new CompoundTag();var l=new ListTag();for(int i=0;i<4;i++)l.add(StringTag.valueOf(i==0?line:"\"\""));f.put("messages",l);f.putString("color","black");var t=new CompoundTag();t.putString("id","minecraft:sign");t.put("front_text",f);return t;}
  static void part3()throws Exception{setup();net();coal();fill(Map.of(Items.STONE,64));hold(box(3,3,3,Blocks.STONE),O,"adv.nbt");cmd("gamemode adventure");print();w(1500);log("SCROLL ADVENTURE may build "+s(()->sp().mayBuild())+", built: "+at(O)+" job "+Arrays.toString(s(()->St.job(st()))));cmd("gamemode creative");wipe(O);cmd("gamemode survival");setb(O.below(),Blocks.STONE.defaultBlockState());fill(Map.of(Items.OAK_SIGN,3));
    var x=one(Blocks.OAK_SIGN.defaultBlockState());x.setBlockEntity(BlockPos.ZERO,sign("{\"translate\":\"%1$s%1$s\",\"with\":[{\"translate\":\"%1$s%1$s\",\"with\":[\"ab\"]}]}"));hold(x,O,"s1.nbt");print();w(900);log("SCROLL SIGN nested translate kept: "+s(()->{var b=(SignBlockEntity)lv().getBlockEntity(O);return b.getFrontText().getMessage(0,false).getString();}));wipe(O);
    var y=one(Blocks.OAK_SIGN.defaultBlockState());y.setBlockEntity(BlockPos.ZERO,sign("{\"text\":\""+"A".repeat(60000)+"\"}"));hold(y,O,"s2.nbt");print();w(2500);log("SCROLL SIGN long text kept: "+s(()->lv().getBlockEntity(O) instanceof SignBlockEntity b?b.getFrontText().getMessage(0,false).getString().length():-1)+" letters, connected "+(m.getConnection()!=null&&m.player!=null)+" screen "+m.screen);w(1500);log("SCROLL SIGN end, connected "+(m.player!=null)+" "+(m.screen==null?"":m.screen.getClass().getSimpleName()));}
}
