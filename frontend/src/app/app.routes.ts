import { Routes } from '@angular/router';
import { UploadComponent } from './components/upload/upload.component';
import { AnalysisDetailComponent } from './components/analysis-detail/analysis-detail.component';

export const routes: Routes = [
  { path: '', redirectTo: 'upload', pathMatch: 'full' },
  { path: 'upload', component: UploadComponent },
  { path: 'analysis/:id', component: AnalysisDetailComponent },
  { path: '**', redirectTo: 'upload' }
];
