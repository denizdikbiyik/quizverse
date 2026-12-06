import React, { useEffect, useState } from 'react';
import { Link, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from 'react-oidc-context';
import { Button, Layout, Menu, Result, Spin, Typography } from 'antd';
import {
  AlertOutlined, AppstoreOutlined, BugOutlined, FlagOutlined, DashboardOutlined, EditOutlined, LogoutOutlined, ProfileOutlined,
  ShoppingOutlined, TagsOutlined, TeamOutlined, ToolOutlined, TrophyOutlined,
} from '@ant-design/icons';
import { roles } from './api';
import { Dashboard } from './pages/Dashboard';
import { Events } from './pages/Events';
import { Errors } from './pages/Errors';
import { Quizzes } from './pages/Quizzes';
import { QuizEditor } from './pages/QuizEditor';
import { Categories } from './pages/Categories';
import { Users } from './pages/Users';
import { Payments } from './pages/Payments';
import { Leaderboard } from './pages/Leaderboard';
import { Reviews } from './pages/Reviews';
import { Tools } from './pages/Tools';
import { Feedback } from './pages/Feedback';

const MENU = [
  { key: '/', icon: <DashboardOutlined />, label: 'Pano' },
  { key: '/events', icon: <ProfileOutlined />, label: 'Olay günlüğü' },
  { key: '/errors', icon: <BugOutlined />, label: 'Hatalar' },
  { key: '/quizzes', icon: <AppstoreOutlined />, label: 'Quizler' },
  { key: '/categories', icon: <TagsOutlined />, label: 'Kategoriler' },
  { key: '/reviews', icon: <EditOutlined />, label: 'Değerlendirme' },
  { key: '/feedback', icon: <FlagOutlined />, label: 'Geri bildirim' },
  { key: '/users', icon: <TeamOutlined />, label: 'Kullanıcılar' },
  { key: '/payments', icon: <ShoppingOutlined />, label: 'Ödemeler & paketler' },
  { key: '/leaderboard', icon: <TrophyOutlined />, label: 'Sıralama & sezon' },
  { key: '/tools', icon: <ToolOutlined />, label: 'Araçlar' },
];

export function App() {
  const auth = useAuth();
  const location = useLocation();
  const [triedLogin, setTriedLogin] = useState(false);

  useEffect(() => {
    if (!auth.isLoading && !auth.isAuthenticated && !auth.activeNavigator && !auth.error && !triedLogin) {
      setTriedLogin(true);
      void auth.signinRedirect();
    }
  }, [auth, triedLogin]);

  if (auth.isLoading || !auth.isAuthenticated) {
    return auth.error
      ? <Result status="error" title="Giriş hatası" subTitle={auth.error.message} extra={<Button onClick={() => auth.signinRedirect()}>Tekrar dene</Button>} />
      : <div style={{ display: 'grid', placeItems: 'center', height: '100vh' }}><Spin size="large" /></div>;
  }
  if (!roles(auth.user?.access_token).includes('ADMIN')) {
    return <Result status="403" title="Yetkisiz" subTitle="Bu panel sadece ADMIN rolüne sahip kullanıcılar içindir."
      extra={<Button onClick={() => auth.signoutRedirect()}>Çıkış yap</Button>} />;
  }

  const selected = MENU.map((m) => m.key).filter((k) => k === '/' ? location.pathname === '/' : location.pathname.startsWith(k));
  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Layout.Sider breakpoint="lg" collapsedWidth={0} width={230} theme="light" style={{ borderRight: '1px solid #eee' }}>
        <div style={{ padding: 20, display: 'flex', alignItems: 'center', gap: 10 }}>
          <div style={{ width: 34, height: 34, borderRadius: 10, background: '#5B4BFF', color: '#fff', display: 'grid', placeItems: 'center', fontWeight: 900 }}>Q</div>
          <Typography.Title level={5} style={{ margin: 0 }}>QuizVerse Admin</Typography.Title>
        </div>
        <Menu mode="inline" selectedKeys={selected} items={MENU.map((m) => ({ ...m, label: <Link to={m.key}>{m.label}</Link> }))} />
      </Layout.Sider>
      <Layout>
        <Layout.Header style={{ background: '#fff', display: 'flex', justifyContent: 'flex-end', alignItems: 'center', gap: 12, borderBottom: '1px solid #eee' }}>
          <AlertOutlined />
          <Typography.Text>{auth.user?.profile.name ?? auth.user?.profile.preferred_username}</Typography.Text>
          <Button icon={<LogoutOutlined />} onClick={() => auth.signoutRedirect()}>Çıkış</Button>
        </Layout.Header>
        <Layout.Content style={{ padding: 24 }}>
          <Routes>
            <Route path="/" element={<Dashboard />} />
            <Route path="/events" element={<Events />} />
            <Route path="/errors" element={<Errors />} />
            <Route path="/quizzes" element={<Quizzes />} />
            <Route path="/quizzes/:id" element={<QuizEditor />} />
            <Route path="/categories" element={<Categories />} />
            <Route path="/feedback" element={<Feedback />} />
            <Route path="/reviews" element={<Reviews />} />
            <Route path="/users" element={<Users />} />
            <Route path="/payments" element={<Payments />} />
            <Route path="/leaderboard" element={<Leaderboard />} />
            <Route path="/tools" element={<Tools />} />
          </Routes>
        </Layout.Content>
      </Layout>
    </Layout>
  );
}
