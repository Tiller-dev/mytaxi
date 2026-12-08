package com.mytaxi.ws;

import com.mytaxi.dto.MapDtos.MapEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes live map changes to every connected client.
 * Topics:
 *  - /topic/map/drivers    drivers appearing/disappearing on the map
 *  - /topic/map/passengers passengers waiting on the main road
 *  - /topic/map/trips      trip lifecycle changes
 *  - /topic/map            everything (handy for the single-page demo UI)
 */
@Component
public class MapEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(MapEventPublisher.class);

    private final SimpMessagingTemplate template;

    public MapEventPublisher(SimpMessagingTemplate template) {
        this.template = template;
    }

    public void driverEvent(String type, Object payload) {
        publish("/topic/map/drivers", type, payload);
    }

    public void passengerEvent(String type, Object payload) {
        publish("/topic/map/passengers", type, payload);
    }

    public void tripEvent(String type, Object payload) {
        publish("/topic/map/trips", type, payload);
    }

    private void publish(String topic, String type, Object payload) {
        MapEvent event = MapEvent.of(type, payload);
        try {
            template.convertAndSend(topic, event);
            template.convertAndSend("/topic/map", event);
        } catch (RuntimeException ex) {
            log.warn("Could not publish {} to {}: {}", type, topic, ex.getMessage());
        }
    }
}
