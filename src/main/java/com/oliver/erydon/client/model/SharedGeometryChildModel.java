package com.oliver.erydon.client.model;


/** Marker for child models that must emit directly through an already-wrapped family context. */
interface SharedGeometryChildModel extends ErydonModel {
    void emitSharedGeometry(RenderContext context);

    static void emit(RenderContext context, ErydonModel model) {
        if (model instanceof SharedGeometryChildModel shared) {
            shared.emitSharedGeometry(context);
        } else {
            context.fallbackConsumer().accept(model);
        }
    }
}
