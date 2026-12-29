import React, { useEffect } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuthStore } from '../../store/authStore';

export const ProtectedRoute: React.FC<{ children: React.ReactNode }> = ({
  children,
}) => {
  const { accessToken, user, loadMe } = useAuthStore();
  const location = useLocation();

  useEffect(() => {
    if (accessToken && !user) {
      loadMe();
    }
  }, [accessToken, user, loadMe]);

  if (!accessToken) {
    return <Navigate to="/login" state={{ from: location.pathname }} replace />;
  }

  return <>{children}</>;
};
