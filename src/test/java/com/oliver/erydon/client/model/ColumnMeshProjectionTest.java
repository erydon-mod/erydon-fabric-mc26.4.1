package com.oliver.erydon.client.model;

import com.oliver.erydon.client.pom.ColumnMeshNormalTransport;
import net.minecraft.resources.Identifier;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ColumnMeshProjectionTest {
    @Test void columnsKeepTheirSourcePlaneAcrossLightingFaceTies() {
        for (String path : new String[]{"aganite_column_circular_double", "aganite_aged_column_circular_double"}) {
            Identifier column = Identifier.fromNamespaceAndPath("erydon", path);
            for (Direction lighting : Direction.values()) for (Direction plane : Direction.values()) {
                assertEquals(plane, SynapheiaRepeatBakedModel.repeatProjectionFace(
                        column, lighting, lighting.getOpposite(), ColumnMeshNormalTransport.tag(plane)));
            }
        }
    }

    @Test void foreignFamiliesAndMalformedTagsRetainOrdinaryProjection() {
        for (Identifier id : new Identifier[]{Identifier.fromNamespaceAndPath("minecraft", "stone"),
                Identifier.fromNamespaceAndPath("other", "aganite_column_circular_double"),
                Identifier.fromNamespaceAndPath("erydon", "aganite_column_circular"),
                Identifier.fromNamespaceAndPath("erydon", "aganite_block")}) {
            for (Direction plane : Direction.values()) {
                assertEquals(Direction.NORTH, SynapheiaRepeatBakedModel.repeatProjectionFace(
                        id, Direction.NORTH, Direction.UP, ColumnMeshNormalTransport.tag(plane)));
            }
        }
        Identifier column = Identifier.fromNamespaceAndPath("erydon", "aganite_column_circular_double");
        for (int tag : new int[]{0, ColumnMeshNormalTransport.tag(), ColumnMeshNormalTransport.tag() | 7,
                ColumnMeshNormalTransport.tag() | 8, 0x0DAE0000, 0x0DAF0000,
                CopingTexturePlane.tag(Direction.UP), CopingTexturePlane.corniceTag(Direction.UP)}) {
            assertEquals(Direction.NORTH, SynapheiaRepeatBakedModel.repeatProjectionFace(
                    column, Direction.NORTH, Direction.UP, tag));
        }
    }

    @Test void copingAndCorniceTexturePlanesRemainIndependent() {
        for (Direction plane : Direction.values()) {
            assertEquals(plane, SynapheiaRepeatBakedModel.repeatProjectionFace(
                    Identifier.fromNamespaceAndPath("erydon", "aganite_coping_georgian"), Direction.NORTH, Direction.NORTH,
                    CopingTexturePlane.tag(plane)));
            assertEquals(plane, SynapheiaRepeatBakedModel.repeatProjectionFace(
                    Identifier.fromNamespaceAndPath("erydon", "aganite_cornice_georgian"), Direction.NORTH, Direction.NORTH,
                    CopingTexturePlane.corniceTag(plane)));
        }
    }
}
