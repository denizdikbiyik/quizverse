import React, { createContext, useCallback, useContext, useState } from 'react';
import { Pressable, Text, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { radius, space, useTheme } from '../theme';

interface ToastItem { id: number; title: string; body?: string; kind: 'info' | 'success' | 'error' }
const ToastCtx = createContext<(t: Omit<ToastItem, 'id'>) => void>(() => undefined);

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [items, setItems] = useState<ToastItem[]>([]);
  const insets = useSafeAreaInsets();
  const t = useTheme();
  const show = useCallback((item: Omit<ToastItem, 'id'>) => {
    const id = Date.now() + Math.random();
    setItems((x) => [...x.slice(-2), { ...item, id }]);
    setTimeout(() => setItems((x) => x.filter((i) => i.id !== id)), 4000);
  }, []);
  return (
    <ToastCtx.Provider value={show}>
      {children}
      <View pointerEvents="box-none" style={{ position: 'absolute', top: insets.top + space(2), left: space(3), right: space(3), gap: space(2), alignItems: 'center' }}>
        {items.map((i) => (
          <Pressable key={i.id} onPress={() => setItems((x) => x.filter((y) => y.id !== i.id))} style={{
            backgroundColor: i.kind === 'error' ? t.danger : i.kind === 'success' ? t.success : t.text,
            borderRadius: radius.md, padding: space(3), maxWidth: 520, width: '100%',
            shadowColor: '#000', shadowOpacity: 0.2, shadowRadius: 8, elevation: 4,
          }}>
            <Text style={{ color: '#fff', fontWeight: '700' }}>{i.title}</Text>
            {i.body ? <Text style={{ color: '#fff', opacity: 0.9, marginTop: 2 }}>{i.body}</Text> : null}
          </Pressable>
        ))}
      </View>
    </ToastCtx.Provider>
  );
}

export const useToast = () => useContext(ToastCtx);
