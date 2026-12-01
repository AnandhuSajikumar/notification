package com.nodev.notification.bl.template;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.exceptionHandler.UnsupportedChannelException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class MessageBuilderRegistry {


    private final Map<Channel, MessageBuilder<?>> builders = new EnumMap<>(Channel.class);


    @Autowired
    public MessageBuilderRegistry(ObjectProvider<MessageBuilder<?>> providers) {
        this(providers.orderedStream().toList());
    }

    public MessageBuilderRegistry(List<MessageBuilder<?>> all) {
        for (MessageBuilder<?> builder : all) {
            Channel channel = builder.channel();

            if (builders.putIfAbsent(channel, builder) != null) {
                throw new IllegalArgumentException(
                        "Two builders registered for channel " + channel
                );
            }
        }
    }

        public boolean support(Channel channel){
            return builders.containsKey(channel);

    }

    //find the builder of a specific channel
    public MessageBuilder<?> forChannel(Channel channel){
        MessageBuilder<?> builder = builders.get(channel);
        if(builder == null){
            throw new UnsupportedChannelException(channel);
        }
        return builder;
    }



}
