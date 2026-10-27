import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createBrowserRouter, RouterProvider } from 'react-router'
import { AppProvider } from './auth/AppContext'
import { Layout } from './components/Layout'
import { AdminEquipmentPage } from './pages/admin/AdminEquipmentPage'
import { AdminRentalsPage } from './pages/admin/AdminRentalsPage'
import { AdminStatsPage } from './pages/admin/AdminStatsPage'
import { AdminSystemPage } from './pages/admin/AdminSystemPage'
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
      { path: 'admin/equipment', element: <AdminEquipmentPage /> },
      { path: 'admin/rentals', element: <AdminRentalsPage /> },
      { path: 'admin/stats', element: <AdminStatsPage /> },
      { path: 'admin/system', element: <AdminSystemPage /> },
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
