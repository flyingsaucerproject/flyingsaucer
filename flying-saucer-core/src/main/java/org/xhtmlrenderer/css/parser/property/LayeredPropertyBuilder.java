package org.xhtmlrenderer.css.parser.property;

import org.w3c.dom.css.CSSPrimitiveValue;
import org.xhtmlrenderer.css.constants.CSSName;
import org.xhtmlrenderer.css.parser.CSSParseException;
import org.xhtmlrenderer.css.parser.PropertyValue;
import org.xhtmlrenderer.css.sheet.PropertyDeclaration;
import org.xhtmlrenderer.css.sheet.StylesheetInfo.Origin;

import java.util.ArrayList;
import java.util.List;

import static org.xhtmlrenderer.css.parser.PropertyValue.Type.VALUE_TYPE_LIST;
import static org.xhtmlrenderer.css.parser.Token.TK_COMMA;

/**
 * Parses a property with a comma-separated list of values, one for every background layer.
 * <p>
 * A single value is represented the same way as without layers.
 * Multiple values are represented as a list of lists: even a layer with a single value is wrapped to a list.
 */
public class LayeredPropertyBuilder extends AbstractPropertyBuilder {
    private final PropertyBuilder layerBuilder;

    public LayeredPropertyBuilder(PropertyBuilder layerBuilder) {
        this.layerBuilder = layerBuilder;
    }

    @Override
    public List<PropertyDeclaration> buildDeclarations(
            CSSName cssName, List<? extends CSSPrimitiveValue> values, Origin origin, boolean important, boolean inheritAllowed) {
        List<List<PropertyValue>> layers = splitLayers(values);
        if (layers.size() == 1) {
            return layerBuilder.buildDeclarations(cssName, values, origin, important, inheritAllowed);
        }

        List<PropertyValue> layerValues = layers.stream()
                .map(layer -> layerBuilder.buildDeclarations(cssName, layer, origin, important, false).get(0))
                .map(declaration -> (PropertyValue) declaration.getValue())
                .toList();
        return List.of(new PropertyDeclaration(cssName, joinLayers(layerValues), important, origin));
    }

    static List<List<PropertyValue>> splitLayers(List<? extends CSSPrimitiveValue> values) {
        List<List<PropertyValue>> layers = new ArrayList<>();
        for (CSSPrimitiveValue cssValue : values) {
            PropertyValue value = (PropertyValue) cssValue;
            if (layers.isEmpty() || value.getOperator() == TK_COMMA) {
                layers.add(new ArrayList<>());
            }
            layers.get(layers.size() - 1).add(value);
        }
        if (layers.isEmpty()) {
            throw new CSSParseException("Value is missing", -1);
        }
        return layers;
    }

    static PropertyValue joinLayers(List<PropertyValue> layers) {
        if (layers.size() == 1) {
            return layers.get(0);
        }
        return new PropertyValue(layers.stream()
                .map(layer -> layer.getPropertyValueType() == VALUE_TYPE_LIST ? layer : new PropertyValue(List.of(layer)))
                .toList());
    }
}
