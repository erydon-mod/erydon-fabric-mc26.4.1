package com.oliver.erydon.client.model;

import com.oliver.erydon.block.CopingBlock;
import com.oliver.erydon.block.CopingConnections;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.client.resources.model.cuboid.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;

final class CopingBakedModel implements ErydonModel {
    private final ErydonModel wrapped;
    private final Map<CopingBlock.Surface,CopingGeometry> geometry;
    private record MeshKey(CopingBlock.Surface surface,CopingConnections.Joins joins,boolean relative) { }
    private final LoadingCache<MeshKey,Mesh> meshes;
    private final Map<Integer,CopingHorizontalTransform> fits=new ConcurrentHashMap<>();
    CopingBakedModel(ErydonModel wrapped,Map<CopingBlock.Surface,CopingGeometry> geometry) {
        this.wrapped=wrapped; this.geometry=geometry;
        meshes=CacheBuilder.newBuilder().maximumSize(1024).build(new CacheLoader<>() {
            @Override public Mesh load(MeshKey key) {
                return geometry.get(key.surface).mesh(getParticleIcon(),key.surface,key.joins,key.relative);
            }
        });
    }
    private Mesh mesh(CopingBlock.Surface surface,CopingConnections.Joins joins,boolean relative) {
        return meshes.getUnchecked(new MeshKey(surface,joins,relative && !surface.aligned()));
    }
    @Override public boolean isVanillaAdapter() { return false; }
    @Override public void emitBlockQuads(BlockAndTintGetter view,BlockState state,BlockPos pos,Supplier<RandomSource> getRandom,RenderContext context) {
        CopingBlock.Surface surface=state.getValue(CopingBlock.SURFACE);
        Direction facing=CopingConnections.facing(view,state,pos);
        Mesh source=mesh(surface,CopingConnections.resolve(view,state,pos,facing),state.getValue(CopingBlock.OFFSET));
        if(surface.aligned()) {
            context.pushTransform(fit(surface,facing));
            try { source.outputTo(context.getEmitter()); } finally { context.popTransform(); }
            return;
        }
        int degrees=degrees(facing);
        context.pushTransform(quad -> {
            quad.tag(CopingTexturePlane.rotate(quad.tag(),degrees/90));
            return true;
        });
        try {
            WorldAlignedYRotation.emit(context,new MeshChild(source),degrees,true);
        } finally {
            context.popTransform();
        }
    }
    @Override public void emitItemQuads(ItemStack stack,Supplier<RandomSource> getRandom,RenderContext context) {
        mesh(CopingBlock.Surface.FLAT,new CopingConnections.Joins(0),false).outputTo(context.getEmitter());
    }
    @Override public List<GeometryQuad> getQuads(BlockState state,Direction face,RandomSource getRandom) {
        if (face!=null) return List.of();
        CopingBlock.Surface surface=state==null ? CopingBlock.Surface.FLAT : state.getValue(CopingBlock.SURFACE);
        int turns=state==null ? 0 : degrees(state.getValue(CopingBlock.FACING))/90;
        List<GeometryQuad> quads=new ArrayList<>();
        mesh(surface,new CopingConnections.Joins(0),state!=null && state.getValue(CopingBlock.OFFSET)).forEach(quad -> {
            GeometryQuad baked=new GeometryQuad(quad, getParticleIcon());
            if(surface.aligned() && state!=null) {
                CopingHorizontalTransform fit=fit(surface,state.getValue(CopingBlock.FACING));
                int[] data=baked.getVertices().clone();
                for(int vertex=0;vertex<4;vertex++) {
                    int i=vertex*8;
                    float x=Float.intBitsToFloat(data[i]),z=Float.intBitsToFloat(data[i+2]);
                    data[i]=Float.floatToRawIntBits(fit.x(x,z)); data[i+2]=Float.floatToRawIntBits(fit.z(x,z));
                    data[i+7]=fit.normal(data[i+7]);
                }
                quads.add(HorizontalUvLock.projectFlatHorizontal(new GeometryQuad(data,baked.getTintIndex(),
                        fit.direction(baked.direction()),baked.getSprite(),baked.isShade())));
                return;
            }
            if (turns==0) { quads.add(baked); return; }
            int[] data=baked.getVertices().clone();
            for (int v=0;v<4;v++) {
                int relative=v*8; float x=Float.intBitsToFloat(data[relative]),z=Float.intBitsToFloat(data[relative+2]);
                for (int t=0;t<turns;t++) { float next=1-z; z=x; x=next; }
                data[relative]=Float.floatToRawIntBits(x); data[relative+2]=Float.floatToRawIntBits(z);
                data[relative+7]=rotatePackedNormal(data[relative+7],turns);
            }
            HorizontalUvLock.apply(data,baked.getSprite(),baked.direction(),turns);
            Direction direction=baked.direction();
            if (direction.getAxis().isHorizontal()) for(int t=0;t<turns;t++) direction=direction.getClockWise();
            quads.add(new GeometryQuad(data,baked.getTintIndex(),direction,baked.getSprite(),baked.isShade()));
        });
        return List.copyOf(quads);
    }
    private CopingHorizontalTransform fit(CopingBlock.Surface surface,Direction facing) {
        return fits.computeIfAbsent(surface.ordinal()*4+facing.get2DDataValue(),
                ignored -> new CopingHorizontalTransform(surface.fit.pose(facing)));
    }
    static int rotatePackedNormal(int packed,int turns) {
        int x=(byte)packed,z=(byte)(packed>>>16);
        for(int turn=0;turn<Math.floorMod(turns,4);turn++) { int next=-z; z=x; x=next; }
        // Preserve the Y component and the shader's fourth byte without requantizing.
        return (packed&0xFF00FF00)|(x&0xFF)|((z&0xFF)<<16);
    }
    private static int degrees(Direction facing) {
        return switch(facing) { case SOUTH -> 90; case WEST -> 180; case NORTH -> 270; default -> 0; };
    }
    private final class MeshChild implements ErydonModel,SharedGeometryChildModel {
        private final Mesh mesh;
        MeshChild(Mesh mesh) { this.mesh=mesh; }
        @Override public void emitSharedGeometry(RenderContext context) { mesh.outputTo(context.getEmitter()); }
        @Override public boolean isVanillaAdapter() { return false; }
        @Override public List<GeometryQuad> getQuads(BlockState state,Direction face,RandomSource getRandom) { return List.of(); }
        @Override public boolean useAmbientOcclusion() { return true; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean usesBlockLight() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return CopingBakedModel.this.getParticleIcon(); }
        @Override public ItemTransforms getTransform() { return wrapped.getTransform(); }
        @Override public ItemOverrides getOverrides() { return wrapped.getOverrides(); }
    }
    @Override public boolean useAmbientOcclusion() { return true; }
    @Override public boolean isGui3d() { return true; }
    @Override public boolean usesBlockLight() { return true; }
    @Override public boolean isCustomRenderer() { return false; }
    @Override public TextureAtlasSprite getParticleIcon() { return wrapped.getParticleIcon(); }
    @Override public ItemTransforms getTransform() { return wrapped.getTransform(); }
    @Override public ItemOverrides getOverrides() { return wrapped.getOverrides(); }
}
