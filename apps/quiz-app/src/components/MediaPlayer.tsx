import React, { useEffect } from 'react';
import { Pressable, Text, View } from 'react-native';
import { Ionicons } from '@expo/vector-icons';
import { setAudioModeAsync, useAudioPlayer, useAudioPlayerStatus } from 'expo-audio';
import { useVideoPlayer, VideoView } from 'expo-video';
import { useI18n } from '../i18n';
import { radius, space, useTheme } from '../theme';
import { fmtDuration, Row } from './ui';

let audioModeSet = false;

/** Audio question player (expo-audio): play / pause / replay with a progress bar. Works on iOS, Android and web. */
export function AudioPlayer({ url }: { url: string }) {
  const t = useTheme();
  const { t: tr } = useI18n();
  const player = useAudioPlayer(url);
  const status = useAudioPlayerStatus(player);

  useEffect(() => {
    if (!audioModeSet) {
      audioModeSet = true;
      setAudioModeAsync({ playsInSilentMode: true }).catch(() => undefined);
    }
  }, []);

  const toggle = () => {
    if (status.playing) {
      player.pause();
    } else {
      if (status.duration > 0 && status.currentTime >= status.duration - 0.05) {
        void player.seekTo(0);
      }
      player.play();
    }
  };
  const progress = status.duration > 0 ? Math.min(1, status.currentTime / status.duration) : 0;

  return (
    <View style={{ backgroundColor: t.primarySoft, borderRadius: radius.md, padding: space(3), gap: space(2) }}>
      <Row gap={3}>
        <Pressable onPress={toggle} accessibilityRole="button" accessibilityLabel={status.playing ? tr('media.pause') : tr('media.play')}
          style={{ width: 48, height: 48, borderRadius: 24, backgroundColor: t.primary, alignItems: 'center', justifyContent: 'center' }}>
          <Ionicons name={status.playing ? 'pause' : 'play'} size={24} color={t.onPrimary} />
        </Pressable>
        <View style={{ flex: 1, gap: 6 }}>
          <View style={{ height: 6, borderRadius: 3, backgroundColor: t.border, overflow: 'hidden' }}>
            <View style={{ width: `${progress * 100}%`, height: 6, backgroundColor: t.primary }} />
          </View>
          <Text style={{ color: t.muted, fontSize: 12 }}>
            {fmtDuration(Math.floor(status.currentTime))} / {fmtDuration(Math.floor(status.duration || 0))}
          </Text>
        </View>
        <Pressable onPress={() => { void player.seekTo(0); player.play(); }} accessibilityLabel={tr('media.replay')} hitSlop={8}>
          <Ionicons name="refresh" size={22} color={t.primary} />
        </Pressable>
      </Row>
    </View>
  );
}

/** Video question player (expo-video) with native controls. */
export function VideoPlayer({ url }: { url: string }) {
  const player = useVideoPlayer(url, (p) => {
    p.loop = false;
  });
  return (
    <View style={{ borderRadius: radius.md, overflow: 'hidden', backgroundColor: '#000' }}>
      <VideoView player={player} style={{ width: '100%', aspectRatio: 16 / 9 }} nativeControls contentFit="contain" />
    </View>
  );
}

export function MediaBlock({ media }: { media?: { type: string; url: string } }) {
  if (!media?.url) return null;
  if (media.type === 'AUDIO') return <AudioPlayer url={media.url} />;
  if (media.type === 'VIDEO') return <VideoPlayer url={media.url} />;
  return null;
}
