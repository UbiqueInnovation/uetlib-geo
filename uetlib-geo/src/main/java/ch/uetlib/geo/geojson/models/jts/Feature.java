package ch.uetlib.geo.geojson.models.jts;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.jspecify.annotations.Nullable;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Feature extends GenericFeature<@Nullable Map<String, Object>, Feature> {

    @JsonIgnore
    @SuppressWarnings(
            "TypeParameterUnusedInFormals") // public API: callers rely on the inferred type
    public <V> @Nullable V getProperty(final String key) {
        final var properties = getProperties();
        if (properties == null) {
            return null;
        }
        //noinspection unchecked
        return (V) properties.get(key);
    }
}
