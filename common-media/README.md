# Optional media source pack
These six files are verified identical implementations formerly used by Xhongguo and YDouyin. They provide playback ownership, command reservation, media projection, identity, timeline and sample validation; they do not discover or control any specific host. Legacy package names are retained for compatibility. Consumers explicitly include these Kotlin/Java source directories in both source and base-AAR modes. The two base AARs do not compile or contain this pack. Host-specific quality, episode, rendering, audio policy, and metadata models remain in consumer projects. Revisit only when a real second use case justifies it; do not require other modules to depend on media.


### MediaSessionCoordinator

Optional owner-event-loop adapter for confirmed media identity, progress and play state,
background/lock events, temporary audio focus loss and user actions. The consumer owns
the actual Android MediaSession, audio manager, foreground service and native player
binding. Requests are not evidence of playback and old generation samples are rejected.
