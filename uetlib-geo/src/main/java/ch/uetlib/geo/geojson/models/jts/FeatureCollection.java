package ch.uetlib.geo.geojson.models.jts;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.jspecify.annotations.Nullable;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class FeatureCollection
        extends GenericFeatureCollection<
                Feature, @Nullable Map<String, Object>, FeatureCollection> {}
