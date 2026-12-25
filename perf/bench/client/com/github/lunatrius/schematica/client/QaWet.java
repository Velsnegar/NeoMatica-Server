package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.schematic.*;import com.github.lunatrius.schematica.station.*;import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.resources.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.state.*;import net.minecraft.world.level.block.state.properties.*;import java.util.*;
public class QaWet extends QaNew{
  static void go()throws Exception{setup();net();cmd("gamemode survival");w(300);up(5);coal(20);boolean create=net.neoforged.fml.ModList.get().isLoaded("create");
    ck("hitch only with Create",create,BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("schematica:rotation_hitch")));ck("recipe only with Create",create,s(()->lv().getRecipeManager().byKey(ResourceLocation.parse("schematica:rotation_hitch")).isPresent()));
    var wet=Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);var x=box(3,1,2,Blocks.STONE_SLAB);for(var p:BlockPos.betweenClosed(0,0,0,2,0,1))x.setBlockState(p,wet);hold(x,O,"wet.nbt");
    fill(Map.of(Items.STONE_SLAB,6));print();ck("needs a bucket",true,until("NO_MATERIAL",4000));ck("none built",0,count(Blocks.STONE_SLAB));w(1300);open();w(1300);ck("list has buckets",6,c(()->StationClient.getMaterials(m.player.containerMenu.containerId).stream().filter(e->e.item()==Items.WATER_BUCKET).mapToInt(e->e.needed()).sum()));shot("w_list");c(()->{m.player.closeContainer();return 0;});
    fill(Map.of(Items.STONE_SLAB,6,Items.WATER_BUCKET,4));w(1500);ck("four of six",true,until("NO_MATERIAL",3000));ck("four built",4,count(Blocks.STONE_SLAB));ck("buckets back",Map.of(Items.STONE_SLAB,2,Items.BUCKET,4),chest());
    fill(Map.of(Items.STONE_SLAB,2,Items.WATER_BUCKET,2));ck("ends",true,idle(5000));ck("buckets back 2",Map.of(Items.BUCKET,2),chest());ck("wet",6,s(()->{int n=0;for(var p:BlockPos.betweenClosed(O,O.offset(2,0,1)))if(lv().getBlockState(p)==wet)n++;return n;}));
    // where there is water already
    wipe(O);for(var p:BlockPos.betweenClosed(O,O.offset(2,0,1)))setb(p.immutable(),Blocks.WATER.defaultBlockState());fill(Map.of(Items.STONE_SLAB,6));print();ck("in water without buckets",true,idle(5000));ck("in water",6,count(Blocks.STONE_SLAB));ck("chest empty",Map.of(),chest());
    log("SCROLL WET "+good+" good, "+bad+" bad");}
}
