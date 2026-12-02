package com.nodev.notification.bl.template;

import com.nodev.notification.bl.entity.enums.Channel;

import java.util.Map;
import java.util.Set;

 public interface MessageBuilder<M extends BuiltMessage> {

    Channel channel();

    Set<String> validate(Map<String, Object> content);

    //Builds the finished message
    M build(Map<String, Object> content, Map<String, Object> variables);

}