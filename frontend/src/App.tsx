import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import MainLayout from './layouts/MainLayout';
import Analytics from './pages/Analytics';
import Billing from './pages/Billing';
import Dashboard from './pages/Dashboard';
const DigitalTwin = lazy(() => import('./pages/DigitalTwin'));
import DoctorWorkstation from './pages/DoctorWorkstation';
import DrugWarehouse from './pages/DrugWarehouse';
import EmergencyDepartment from './pages/EmergencyDepartment';
import ExamStation from './pages/ExamStation';
import IcuMonitor from './pages/IcuMonitor';
import InpatientManagement from './pages/InpatientManagement';
import InternetHospital from './pages/InternetHospital';
import KnowledgeBase from './pages/KnowledgeBase';
import DataGovernance from './pages/DataGovernance';
import NlQuery from './pages/NlQuery';
import Login from './pages/Login';
import OperatingRoom from './pages/OperatingRoom';
import Patient360 from './pages/Patient360';
import PatientPortal from './pages/PatientPortal';
import Patients from './pages/Patients';
import Pharmacy from './pages/Pharmacy';
import Registration from './pages/Registration';
import SupplyManagement from './pages/SupplyManagement';
import SystemAdmin from './pages/SystemAdmin';
import WardStation from './pages/WardStation';
import { getToken } from './api/client';

/** 登录守卫：未登录跳转 /login */
function RequireAuth({ children }: { children: JSX.Element }) {
  const location = useLocation();
  if (!getToken()) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  }
  return children;
}

/**
 * 应用路由。
 */
export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route
        path="/"
        element={
          <RequireAuth>
            <MainLayout />
          </RequireAuth>
        }
      >
        <Route index element={<Dashboard />} />
        <Route path="registration" element={<Registration />} />
        <Route path="workstation" element={<DoctorWorkstation />} />
        <Route path="patient-360" element={<Patient360 />} />
        <Route path="patients" element={<Patients />} />
        <Route path="pharmacy" element={<Pharmacy />} />
        <Route path="drug-warehouse" element={<DrugWarehouse />} />
        <Route path="exam-station" element={<ExamStation />} />
        <Route path="internet-hospital" element={<InternetHospital />} />
        <Route path="billing" element={<Billing />} />
        <Route path="inpatient" element={<InpatientManagement />} />
        <Route path="ward-station" element={<WardStation />} />
        <Route path="icu" element={<IcuMonitor />} />
        <Route path="emergency" element={<EmergencyDepartment />} />
        <Route path="operating-room" element={<OperatingRoom />} />
        <Route path="supply" element={<SupplyManagement />} />
        <Route path="analytics" element={<Analytics />} />
        <Route path="knowledge" element={<KnowledgeBase />} />
        <Route path="nl-query" element={<NlQuery />} />
        <Route path="data-governance" element={<DataGovernance />} />
        <Route path="system" element={<SystemAdmin />} />
      </Route>
      <Route
        path="/patient"
        element={
          <RequireAuth>
            <PatientPortal />
          </RequireAuth>
        }
      />
      <Route
        path="/digital-twin"
        element={
          <RequireAuth>
          <Suspense fallback={<div style={{ padding: 24 }}>数字孪生场景加载中…</div>}><DigitalTwin /></Suspense>
          </RequireAuth>
        }
      />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
