import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { AppProvider } from './auth/AppContext'
import { ApprovalsPage } from './pages/ApprovalsPage'
import { Layout } from './components/Layout'
import { EquipmentDetailPage } from './pages/EquipmentDetailPage'
import { EquipmentPage } from './pages/EquipmentPage'
import { HomePage } from './pages/HomePage'
import { MyPage } from './pages/MyPage'
import { RentPage } from './pages/RentPage'

const queryClient = new QueryClient({ defaultOptions: { queries: { staleTime: 30_000, retry: 1 } } })

const router = createBrowserRouter([
  {
    element: <Layout />,
    children: [
      { index: true, element: <HomePage /> },
      { path: 'equipment', element: <EquipmentPage /> },
      { path: 'equipment/:id', element: <EquipmentDetailPage /> },
      { path: 'rent', element: <RentPage /> },
      { path: 'my', element: <MyPage /> },
      { path: 'approvals', element: <ApprovalsPage /> },
      // 관리자 화면은 관리자만 쓰므로 들어갈 때 따로 받는다
      { path: 'admin/equipment', lazy: () => import('./pages/admin/AdminEquipmentPage').then((m) => ({ Component: m.AdminEquipmentPage })) },
      { path: 'admin/rentals', lazy: () => import('./pages/admin/AdminRentalsPage').then((m) => ({ Component: m.AdminRentalsPage })) },
      { path: 'admin/stats', lazy: () => import('./pages/admin/AdminStatsPage').then((m) => ({ Component: m.AdminStatsPage })) },
      { path: 'admin/system', lazy: () => import('./pages/admin/AdminSystemPage').then((m) => ({ Component: m.AdminSystemPage })) },
      { path: '*', element: <HomePage /> },
    ],
  },
])

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AppProvider>
        <RouterProvider router={router} />
      </AppProvider>
    </QueryClientProvider>
  )
}
